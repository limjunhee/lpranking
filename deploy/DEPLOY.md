# LPRanking 배포 안내 (T2-5 1차 배포, T3-8 운영 공개)

> **T2-5(①~⑪)**: Spring Boot만 AWS에 올려 서버에서 랭크 수집기를 돌린다.
> **T3-8(Ⓐ~Ⓚ, 아래쪽)**: 화면(React)·Nginx·HTTPS를 붙여 `https://lpranking.duckdns.org`로 공개한다. 이미 T2-5를 마친 서버에 이어서 한다.
> 리전: **아시아 태평양(시드니) `ap-southeast-2`** (무료 플랜에서는 프로젝트가 시드니에 묶여 있다).
> AWS 콘솔 화면의 메뉴 이름은 조금씩 바뀔 수 있다. 이름이 다르면 비슷한 항목을 찾는다.
> **비밀값(비밀번호·키·.pem 파일)은 이 문서, 채팅, 스크린샷, Git 어디에도 넣지 않는다.**

## 0. 전체 그림

```
내 PC ──(SSH 22, 내 IP만)──▶ EC2 (Amazon Linux 2023)
      ──(8080, 내 IP만, 확인용)──▶   └─ Docker 컨테이너: Spring Boot (:8080)
                                           │ 3306 (EC2 보안 그룹에서만)
                                           ▼
                                       RDS (MySQL 8, 외부 접속 불가)
```

순서: ① jar 빌드 → ② 보안 그룹 2개 → ③ RDS → ④ EC2 → ⑤ SSH 접속 → ⑥ 서버 준비 → ⑦ DB·계정 만들기 → ⑧ 파일 올리기 → ⑨ 환경 변수 파일 → ⑩ 실행 → ⑪ 확인

---

## ① 내 PC에서 jar 빌드

```powershell
cd C:\lpranking
.\gradlew clean bootJar
```

- `build\libs\lpranking.jar` 하나가 생기면 된다 (일반 jar는 만들지 않게 설정해 두었다).
- 서버(메모리 1GB)에서 Gradle 빌드를 하지 않으려고 PC에서 미리 만든다.

## ② 보안 그룹 2개 만들기 (EC2 콘솔 → 네트워크 및 보안 → 보안 그룹 → 보안 그룹 생성)

보안 그룹은 "어디서 오는 어떤 연결을 받을지" 정하는 방화벽이다. VPC는 기본 VPC를 그대로 쓴다.

| 이름 | 인바운드 규칙 | 용도 |
|---|---|---|
| `lpranking-app-sg` | SSH(TCP 22) — 소스 **내 IP** / 사용자 지정 TCP 8080 — 소스 **내 IP** | EC2. 접속과 Swagger 확인은 나만 |
| `lpranking-db-sg` | MySQL/Aurora(TCP 3306) — 소스 **`lpranking-app-sg`**(보안 그룹을 고른다) | RDS. EC2에서만 DB에 접속 |

- 아웃바운드는 기본값(전체 허용) 그대로 둔다. Riot API를 불러야 하기 때문이다.
- "내 IP"는 집 인터넷 주소라 바뀔 수 있다. 나중에 SSH가 갑자기 안 되면 이 규칙을 새 IP로 고친다.

## ③ RDS(MySQL) 만들기 (RDS 콘솔 → 데이터베이스 생성)

| 항목 | 선택 |
|---|---|
| 생성 방식 | 표준 생성 |
| 엔진 | MySQL, 버전 8.0.x 또는 8.4.x |
| 템플릿 | **프리 티어**(보이면) 또는 개발/테스트 |
| 배포 | 단일 AZ (다중 AZ는 비용 2배) |
| DB 인스턴스 식별자 | `lpranking-db` |
| 마스터 사용자 이름 | `admin` (관리용. 앱은 따로 만든 `lpranking` 계정을 쓴다) |
| 자격 증명 관리 | **자체 관리**, 강력한 비밀번호 직접 입력 (Secrets Manager는 별도 요금) |
| 인스턴스 클래스 | `db.t4g.micro` 또는 `db.t3.micro` |
| 스토리지 | gp3, 20 GiB, **스토리지 자동 조정 끄기** |
| 컴퓨팅 리소스 | EC2 컴퓨팅 리소스에 연결 안 함 |
| 퍼블릭 액세스 | **아니요** |
| VPC 보안 그룹 | 기존 항목 선택 → `lpranking-db-sg`만 남기고 `default`는 뺀다 |
| 추가 구성 → 초기 데이터베이스 이름 | **비워 둔다** (⑦에서 utf8mb4로 직접 만든다) |
| 성능 개선 도우미 / 향상된 모니터링 | 끈다 |

- 마스터 비밀번호는 비밀번호 관리자 등 안전한 곳에만 적어 둔다.
- 생성에 5~15분 걸린다. 상태가 **사용 가능**이 되면 **연결 및 보안 → 엔드포인트**(`lpranking-db.xxxx.ap-southeast-2.rds.amazonaws.com`)를 복사해 둔다.

## ④ EC2 만들기 (EC2 콘솔 → 인스턴스 시작)

| 항목 | 선택 |
|---|---|
| 이름 | `lpranking-server` |
| AMI | **Amazon Linux 2023** |
| 아키텍처 | 64비트(x86) — `t4g` 계열을 고르면 Arm. 우리 Docker 이미지는 둘 다 된다 |
| 인스턴스 유형 | **프리 티어 사용 가능** 표시가 있는 작은 유형 (예: `t3.micro`) |
| 키 페어 | **새 키 페어 생성** → 이름 `lpranking-key`, RSA, `.pem` → 다운로드 |
| 네트워크 | 기본 VPC, **퍼블릭 IP 자동 할당: 활성화** |
| 방화벽(보안 그룹) | 기존 보안 그룹 선택 → `lpranking-app-sg` |
| 스토리지 | gp3 20 GiB |

- **`.pem` 키 파일은 프로젝트 폴더 밖**에 둔다. 예: `C:\Users\<사용자>\.ssh\lpranking-key.pem`. 잃어버리면 다시 받을 수 없다.
- 인스턴스가 **실행 중**이 되면 **퍼블릭 IPv4 주소**를 복사해 둔다. 인스턴스를 중지했다가 다시 켜면 이 주소가 바뀐다 (고정 주소는 T3-8에서 탄력적 IP로).

## ⑤ 내 PC에서 SSH 접속 (PowerShell)

```powershell
$key = "$env:USERPROFILE\.ssh\lpranking-key.pem"
ssh -i $key ec2-user@<퍼블릭 IPv4>
```

- 처음 접속하면 `Are you sure you want to continue connecting` → `yes`.
- `UNPROTECTED PRIVATE KEY FILE` 오류가 나면 키 파일 권한을 나만 읽게 바꾼다.

```powershell
icacls $key /inheritance:r
icacls $key /grant:r "$($env:USERNAME):(R)"
```

## ⑥ 서버 준비 (여기부터는 SSH로 접속한 서버에서)

```bash
# Docker 설치와 자동 시작
sudo dnf update -y
sudo dnf install -y docker
sudo systemctl enable --now docker
sudo usermod -aG docker ec2-user
exit
```

다시 접속한 뒤(`ssh ...`), `docker version`이 오류 없이 나오면 된다.

```bash
# 스왑 1GB: 메모리 1GB 서버에서 메모리가 모자라 앱이 강제 종료되는 것을 막는 예비 공간
sudo dd if=/dev/zero of=/swapfile bs=1M count=1024
sudo chmod 600 /swapfile
sudo mkswap /swapfile
sudo swapon /swapfile
echo '/swapfile swap swap defaults 0 0' | sudo tee -a /etc/fstab
free -h

# 배포 폴더
mkdir -p ~/lpranking/app
```

## ⑦ DB와 앱 전용 계정 만들기

RDS는 외부에서 접속할 수 없으므로 EC2에서 MySQL 클라이언트를 Docker로 잠깐 띄워 접속한다.

```bash
docker run -it --rm mysql:8.4 mysql -h <RDS 엔드포인트> -u admin -p
```

마스터 비밀번호를 입력하고, 아래 SQL을 실행한다 (`<앱용 새 비밀번호>`는 **로컬과 다른** 새 비밀번호).

```sql
CREATE DATABASE lpranking DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE USER 'lpranking'@'%' IDENTIFIED BY '<앱용 새 비밀번호>';
GRANT ALL PRIVILEGES ON lpranking.* TO 'lpranking'@'%';
FLUSH PRIVILEGES;
exit
```

- `'%'`(어디서든)로 만드는 이유: EC2의 내부 주소는 바뀔 수 있다. 대신 RDS 보안 그룹이 EC2에서 오는 연결만 받으므로 실제로는 EC2에서만 접속된다.
- 테이블은 만들지 않는다. 앱이 처음 켜질 때 Hibernate가 만든다 (`ddl-auto=update`).

## ⑧ 파일 올리기 (내 PC PowerShell, `C:\lpranking`에서)

```powershell
scp -i $key build\libs\lpranking.jar Dockerfile ec2-user@<퍼블릭 IPv4>:~/lpranking/app/
```

## ⑨ 환경 변수 파일 만들기 (서버)

```bash
# JWT 비밀키를 새로 만든다 (출력된 값을 아래 파일에 붙여 넣는다)
openssl rand -base64 32

sudo dnf install -y nano
nano ~/lpranking/lpranking.env
```

- 내용은 저장소의 `deploy/lpranking.env.example`을 보고 실제 값으로 채운다.
- 저장(`Ctrl+O`, Enter) → 나가기(`Ctrl+X`) 후, 나만 읽을 수 있게 한다.

```bash
chmod 600 ~/lpranking/lpranking.env
```

- 이 파일은 `~/lpranking/app`(Docker 빌드 폴더) **밖**에 둔다. 이미지에 섞이지 않게 하기 위해서다.

## ⑩ 이미지 만들고 실행 (서버)

```bash
cd ~/lpranking/app
docker build -t lpranking:1 .
docker run -d --name lpranking --restart unless-stopped \
  --env-file ~/lpranking/lpranking.env -p 8080:8080 lpranking:1
docker logs -f lpranking
```

- `--restart unless-stopped`: 서버가 재부팅되거나 앱이 죽어도 자동으로 다시 켜진다.
- `docker logs -f`는 `Ctrl+C`로 나와도 앱은 계속 돈다.

## ⑪ 확인 (T2-5 완료 조건: 서버에서 수집기 동작)

1. 로그에 `Started LprankingApplication`이 나온다. 바로 이어서 첫 수집 줄이 나온다: `랭크 수집 완료: 대상 0명 …` (운영 DB는 비어 있어서 0명이 정상).
2. 내 PC 브라우저에서 `http://<퍼블릭 IPv4>:8080/swagger-ui/index.html`을 연다.
   - 회원가입 → 로그인 → 리그 생성 → Riot ID 등록 (운영 DB는 로컬과 별개라 처음부터 다시 등록한다).
3. 서버에서 `docker restart lpranking` (또는 5분 기다림) → `docker logs lpranking`에 `랭크 수집 완료: 대상 N명, 저장 N, …, 실패 0`.
4. DB에 쌓였는지 확인한다.

```bash
docker run -it --rm mysql:8.4 mysql -h <RDS 엔드포인트> -u lpranking -p lpranking \
  -e "SELECT player_id, tier, division, lp, score, captured_at FROM rank_snapshots;"
```

---

## 다시 배포할 때 (T3-8 이후 기준)

T3-8부터 서버 주소는 탄력적 IP로 고정이고, Spring Boot는 **서버 안(127.0.0.1)에만** 연다.

**백엔드만 바뀐 경우**

- 백엔드와 화면이 둘 다 바뀌었으면 아래 두 가지를 모두 한다.
- `clean`이 `build` 폴더를 지우므로, 로컬에서 VS Code로 백엔드를 띄워 두었다면 먼저 정지한다.

```powershell
# 내 PC (C:\lpranking)
.\gradlew clean bootJar
scp -i $key build\libs\lpranking.jar ec2-user@<탄력적 IP>:~/lpranking/app/
```

```bash
# 서버 (태그 번호를 하나씩 올린다: 지금 몇 번인지는 docker images 로 확인. 2026-11-29 운영은 lpranking:5 → 다음은 6)
cd ~/lpranking/app
docker build -t lpranking:6 .
docker rm -f lpranking
docker run -d --name lpranking --restart unless-stopped \
  --env-file ~/lpranking/lpranking.env -p 127.0.0.1:8080:8080 lpranking:6
docker image prune -f
```

- 옛 태그(예: `lpranking:5`)는 되돌릴 때를 위해 며칠 남겨 두고, 문제가 없으면 `docker image rm lpranking:5`.

**화면만 바뀐 경우**

```powershell
# 내 PC (C:\lpranking\frontend)
npm run build
# 서버에 지난번 web-new가 남아 있으면 scp가 그 "안에" dist를 넣어 버린다 → 먼저 지운다
ssh -i $key ec2-user@<탄력적 IP> "rm -rf ~/lpranking/web-new"
scp -i $key -r dist ec2-user@<탄력적 IP>:~/lpranking/web-new
```

```bash
# 서버: index.html과 assets가 바로 보이는지 확인 (dist가 보이면 위의 rm부터 다시)
ls ~/lpranking/web-new
# 새 파일로 통째로 바꾼다 (Nginx는 다시 켤 필요 없음)
sudo rm -rf /usr/share/nginx/lpranking
sudo mv ~/lpranking/web-new /usr/share/nginx/lpranking
```

- 바로 반영된다. 화면이 그대로면 브라우저에서 `Ctrl+F5`.

**Nginx 설정을 바꿀 때** (HTTPS를 붙인 뒤)

- 서버 파일에는 certbot이 덧붙인 443 설정이 있으므로 **저장소 파일로 덮어쓰지 않는다**. 서버 파일을 직접 고친다.

```bash
sudo cp /etc/nginx/conf.d/lpranking.conf ~/lpranking/lpranking.conf.bak
sudo nano /etc/nginx/conf.d/lpranking.conf
sudo nginx -t
sudo systemctl reload nginx
```

- `nginx -t`가 실패하면 reload하지 말고 백업으로 되돌린다: `sudo cp ~/lpranking/lpranking.conf.bak /etc/nginx/conf.d/lpranking.conf`
- 바꾼 내용은 저장소의 `deploy/nginx/lpranking.conf`에도 같은 자리에 반영해 둔다(80번 블록 기준).
- 실수로 덮어써서 HTTPS가 사라졌다면: `sudo certbot --nginx -d lpranking.duckdns.org --redirect`를 다시 실행하면 있던 인증서로 443 설정을 다시 덧붙인다. 기존 인증서를 어떻게 할지 물으면 `1`(Attempt to reinstall)을 고른다.

## 자주 나는 문제

| 증상 | 원인 | 해결 |
|---|---|---|
| SSH가 안 됨 (멈춤·Timeout) | 집 IP가 바뀌어 보안 그룹 22번 규칙과 다름 | `lpranking-app-sg`의 SSH(22) 규칙을 "내 IP"로 다시 저장 (T3-8 전에는 8080도). `scp`의 `Connection timed out`도 같은 원인 |
| 로그에 `Communications link failure` | EC2에서 RDS로 연결 안 됨 | RDS 보안 그룹에 `lpranking-app-sg` 3306 규칙, `DB_URL`의 엔드포인트 확인 |
| `Access denied for user 'lpranking'` | 계정·비밀번호 불일치 | ⑦의 비밀번호와 `lpranking.env`의 `DB_PASSWORD` 비교 (화면에 출력하지 말고) |
| 컨테이너가 계속 재시작, `docker ps -a`에 `Exited (137)` | 메모리 부족으로 강제 종료 | ⑥의 스왑이 켜졌는지(`free -h`) 확인 |
| 수집 로그에 `Riot API 키가 거부되어` | `RIOT_API_KEY`가 틀리거나 개발 키 | 개인 키로 바꾸고 `docker rm -f` → `docker run` 다시 |
| 앱이 바로 꺼지고 `WeakKeyException` | `JWT_SECRET`이 32바이트보다 짧음 | `openssl rand -base64 32` 값을 그대로 넣었는지 확인 |
| Swagger에서 로그인해도 401 | `COOKIE_SECURE=true`인데 HTTP로 접속 | T3-8(HTTPS) 전까지는 `false` |
| (T3-8) `https://`가 안 열림, 연결 시간 초과 | 보안 그룹에 443 규칙이 없음 | Ⓓ의 HTTPS(443) 규칙 확인 |
| (T3-8) certbot이 `Timeout during connect`·`unauthorized` | 도메인이 아직 탄력적 IP를 가리키지 않거나 80번이 막힘 | `nslookup lpranking.duckdns.org`가 탄력적 IP인지, Ⓓ의 HTTP(80) 규칙, `sudo nginx -t` |
| (T3-8) `dnf`에 `python3-certbot-nginx`가 없다고 나옴 | 저장소에 패키지가 없는 경우 | Ⓗ 아래의 "패키지가 없을 때" 방법 |
| (T3-8) 화면은 뜨는데 "서버와 연결할 수 없습니다" | Spring 컨테이너가 꺼졌거나 127.0.0.1:8080으로 안 열림 | `docker ps`, `docker logs lpranking`, `curl -s -o /dev/null -w "%{http_code}" http://127.0.0.1:8080/api/auth/me`(401이면 정상) |
| (T3-8) 로그인은 되는데 새로고침하면 다시 로그인 화면 | `COOKIE_SECURE=true`인데 `http://`로 접속 | 항상 `https://`로. 80번은 HTTPS로 자동 이동하게 되어 있음(Ⓗ의 `--redirect`) |
| (T3-8) `/leagues/3`에서 새로고침하면 404 | Nginx의 `try_files`가 없음 | 서버의 `/etc/nginx/conf.d/lpranking.conf`에 `try_files $uri $uri/ /index.html;`이 있는지 확인(저장소 파일과 비교만, 덮어쓰지 않음), `sudo nginx -t`, `sudo systemctl reload nginx` |
| (T3-8) 갑자기 `https://`가 안 열리고 `http://`만 됨 | 서버 Nginx 설정을 저장소 파일로 덮어써 certbot의 443 설정이 사라짐 | `sudo certbot --nginx -d lpranking.duckdns.org --redirect` 다시 실행 |
| (T4) 서버의 `~/lpranking/web-new` 안에 `index.html` 대신 `dist`가 보임 | 지난번 `web-new`가 남아 있는 상태에서 `scp -r dist …/web-new`를 해서 그 안에 `dist`가 들어감 | 서버에서 `rm -rf ~/lpranking/web-new` 후 다시 `scp`. 또는 `web-new/dist/assets`의 파일 이름이 PC의 `frontend\dist\assets`와 같으면 `sudo mv ~/lpranking/web-new/dist /usr/share/nginx/lpranking` |
| (T4) 화면 교체 때 서버에서 `ls: cannot access '/home/ec2-user/lpranking/web-new'` | `scp -r dist`가 실제로는 안 올라감. PowerShell 변수(`$key` 등)는 **만든 그 창에서만** 남아 있어, 다른 창에서 `scp`를 실행하면 키 경로가 비어 실패한다 | `scp`를 실행할 창에서 `$key = "$env:USERPROFILE\.ssh\lpranking-key.pem"`부터 다시 만들고 올린 뒤, 서버에서 `ls ~/lpranking/web-new`로 `index.html`·`assets` 확인 |

## 비용과 정리

- (T3-8) 탄력적 IP와 공인 IPv4 주소는 시간당 소액이 크레딧에서 차감된다. **인스턴스에 연결하지 않은 탄력적 IP를 남겨 두지 않는다**(쓰지 않는 주소도 요금이 나간다). Nginx·Let's Encrypt 인증서·DuckDNS는 무료다.

- 무료 플랜 크레딧으로 EC2·RDS·퍼블릭 IPv4·스토리지 요금이 차감된다. 콘솔 홈의 **비용 및 사용량**에서 남은 크레딧을 자주 확인한다. RDS가 가장 큰 몫이다.
- 크레딧을 다 쓰거나 기간이 끝나면 무료 플랜 서비스 접근이 끝난다. 계속 운영하려면 그 전에 유료 플랜으로 올릴지 정한다 (올리기 전에 예산 알림 필수).
- 잠깐 멈추려면 EC2·RDS를 **중지**한다. RDS는 중지해도 7일 뒤 자동으로 다시 켜진다.
- 완전히 그만둘 때는 EC2 **종료**, RDS **삭제**(최종 스냅샷 여부 선택), 보안 그룹 삭제.

---

# T3-8 운영 공개 (화면·Nginx·HTTPS)

> 목표: `https://lpranking.duckdns.org`에서 회원가입부터 랭킹·그래프까지 전체 흐름이 동작한다 (명세 §10 T3-8 완료 조건).
> 운영 서버는 지금 T3-1 버전이다. 이번에 **T3-2~T3-10 백엔드와 화면을 함께** 올린다. DB 구조 변경은 없고, RDS 데이터(지금까지 쌓인 랭크 기록)는 그대로 이어진다.

## 0. 바뀌는 그림

```
친구들 ──(HTTPS 443 / HTTP 80 → 443으로 이동)──▶ EC2 (탄력적 IP)
                                                 ├─ Nginx: 화면 파일 직접 응답, /api/* 만 ↓ 전달
                                                 └─ Docker: Spring Boot (127.0.0.1:8080, 밖에서는 안 보임)
                                                         │ 3306
                                                         ▼
                                                     RDS (MySQL)
내 PC ──(SSH 22, 내 IP만)──▶ EC2
```

순서: Ⓐ DuckDNS → Ⓑ 탄력적 IP → Ⓒ DuckDNS에 IP 연결 → Ⓓ 보안 그룹 80·443 → Ⓔ 내 PC 빌드·업로드 → Ⓕ Nginx(HTTP) → Ⓖ 화면 확인(HTTP) → Ⓗ 인증서(HTTPS) → Ⓘ 환경 변수·새 백엔드 → Ⓙ 전체 확인 → Ⓚ 8080 규칙 삭제

## Ⓐ DuckDNS 도메인 (사용자가 직접)

1. `https://www.duckdns.org`에서 GitHub 또는 Google 계정으로 로그인한다.
2. **sub domain**에 `lpranking`을 넣고 **add domain**. 이미 있으면 다른 이름으로 하고, 아래 모든 `lpranking.duckdns.org`와 `deploy/nginx/lpranking.conf`의 `server_name`을 바꾼다.
3. 화면 위의 **token**은 비밀값이다. 채팅·스크린샷·Git에 넣지 않는다(이번 방식은 token을 쓰지 않는다).

## Ⓑ 탄력적 IP (EC2 콘솔 → 네트워크 및 보안 → 탄력적 IP)

1. **탄력적 IP 주소 할당** → Amazon의 IPv4 주소 풀 → **할당**.
2. 만든 주소를 선택 → **작업 → 탄력적 IP 주소 연결** → 리소스 유형 **인스턴스**, 인스턴스 `lpranking-server` → **연결**.
3. 이 주소를 메모한다. **이제부터 서버 주소는 이 탄력적 IP**다(예전 퍼블릭 IP는 없어진다). 처음 SSH 접속할 때 `Are you sure ...`가 다시 나오면 `yes`.

## Ⓒ DuckDNS에 IP 연결

1. DuckDNS 화면의 `lpranking` 줄에서 **current ip**에 탄력적 IP를 넣고 **update ip**.
2. 내 PC PowerShell에서 확인: `nslookup lpranking.duckdns.org` → 주소가 탄력적 IP면 된다(반영까지 몇 분 걸릴 수 있다).

## Ⓓ 보안 그룹 `lpranking-app-sg` 인바운드 규칙 편집

| 유형 | 포트 | 소스 | 설명 |
|---|---|---|---|
| HTTP | 80 | **Anywhere-IPv4** (`0.0.0.0/0`) | `http` (HTTPS로 이동 + 인증서 발급 확인용) |
| HTTPS | 443 | **Anywhere-IPv4** (`0.0.0.0/0`) | `https` |
| SSH | 22 | 내 IP (그대로) | |
| 사용자 지정 TCP | 8080 | 내 IP (그대로) | **Ⓚ에서 삭제** |

## Ⓔ 내 PC에서 빌드하고 올리기 (PowerShell)

```powershell
cd C:\lpranking
.\gradlew clean bootJar
cd frontend
npm install
npm run build
cd ..
$key = "$env:USERPROFILE\.ssh\lpranking-key.pem"
scp -i $key build\libs\lpranking.jar ec2-user@<탄력적 IP>:~/lpranking/app/
scp -i $key -r frontend\dist ec2-user@<탄력적 IP>:~/lpranking/web-new
scp -i $key deploy\nginx\lpranking.conf ec2-user@<탄력적 IP>:~/lpranking/
```

- `frontend\dist`가 화면 파일이다. 서버(1GB)에서 빌드하지 않으려고 PC에서 만든다.

## Ⓕ Nginx 설치와 설정 (서버)

```bash
sudo dnf install -y nginx
sudo rm -rf /usr/share/nginx/lpranking
sudo mv ~/lpranking/web-new /usr/share/nginx/lpranking
sudo cp ~/lpranking/lpranking.conf /etc/nginx/conf.d/lpranking.conf
sudo nginx -t
sudo systemctl enable --now nginx
```

- `nginx -t`가 `syntax is ok`, `test is successful`이면 된다.

## Ⓖ HTTP로 화면 확인

- 브라우저에서 `http://lpranking.duckdns.org` → **로그인 화면**이 뜨면 된다(아직 HTTP, 자물쇠 없음).
- 이 시점의 백엔드는 옛 버전(T3-1)이라 로그인은 Ⓘ 뒤에 확인한다.

## Ⓗ HTTPS 인증서 (Let's Encrypt, 서버)

```bash
sudo dnf install -y certbot python3-certbot-nginx
sudo certbot --nginx -d lpranking.duckdns.org --redirect
```

- 이메일(인증서 만료 안내용)과 이용 약관 동의를 묻는다. **약관 동의와 이메일 입력은 직접** 한다.
- 성공하면 certbot이 `/etc/nginx/conf.d/lpranking.conf`에 443(HTTPS) 설정과 **HTTP→HTTPS 자동 이동**을 덧붙인다.
- ⚠️ 이때부터 **서버의 설정 파일이 원본**이다. 저장소의 `deploy/nginx/lpranking.conf`(80번만 있는 처음 상태)로 서버 파일을 다시 덮어쓰면 HTTPS 설정이 사라진다. 설정을 바꿀 때는 위쪽 "다시 배포할 때"의 "Nginx 설정을 바꿀 때"를 따른다.
- 자동 갱신(3개월마다)이 켜져 있는지 확인한다.

```bash
sudo systemctl enable --now certbot-renew.timer
sudo certbot renew --dry-run
```

- `dry-run`이 `Congratulations, all simulated renewals succeeded`면 된다.

**패키지가 없을 때** (`No match for argument: python3-certbot-nginx`):

```bash
sudo dnf install -y python3-pip augeas-libs
sudo python3 -m venv /opt/certbot
sudo /opt/certbot/bin/pip install --upgrade pip
sudo /opt/certbot/bin/pip install certbot certbot-nginx
sudo ln -sf /opt/certbot/bin/certbot /usr/bin/certbot
sudo certbot --nginx -d lpranking.duckdns.org --redirect
echo "0 3,15 * * * root /opt/certbot/bin/certbot renew -q" | sudo tee /etc/cron.d/certbot
```

(마지막 줄은 하루 두 번 갱신을 시도하는 예약 작업이다. 만료 30일 전부터만 실제로 갱신된다. `cron`이 없으면 `sudo dnf install -y cronie && sudo systemctl enable --now crond`.)

## Ⓘ 운영 환경 변수 바꾸고 새 백엔드 실행 (서버)

```bash
nano ~/lpranking/lpranking.env
```

- `COOKIE_SECURE=true`, `SWAGGER_ENABLED=false`로 바꾼다. 다른 값(비밀값)은 그대로. 저장 후 나간다.
- (선택) 닉네임 동기화 시각을 바꾸려면 `RIOT_ID_SYNC_CRON=...` (없으면 매일 04:00).

```bash
cd ~/lpranking/app
docker build -t lpranking:3 .
docker rm -f lpranking
docker run -d --name lpranking --restart unless-stopped \
  --env-file ~/lpranking/lpranking.env -p 127.0.0.1:8080:8080 lpranking:3
docker logs -f lpranking
```

- `-p 127.0.0.1:8080:8080`: Spring Boot를 **서버 안에서만** 열어서 밖에서는 Nginx(443)를 거쳐야만 API에 닿는다.
- 로그에 `Started LprankingApplication`과 `랭크 수집 완료: … 실패 0`이 나오면 `Ctrl+C`.
- 확인: `curl -s -o /dev/null -w "%{http_code}\n" http://127.0.0.1:8080/api/auth/me` → `401`이면 정상.

## Ⓙ 전체 확인 (T3-8 완료 조건)

| 해 볼 것 | 기대 결과 |
|---|---|
| `http://lpranking.duckdns.org` | 자동으로 `https://`로 이동, 주소창에 자물쇠 |
| 회원가입 → 자동 로그인 | 내 리그 목록 |
| 새로고침 | 로그인 유지 (Secure 쿠키가 HTTPS로 전송됨) |
| 리그 만들기 → 상세 → **초대 코드 복사** | 버튼이 "복사됨" (HTTPS라 이제 동작) |
| 다른 기기(휴대폰)에서 다른 계정으로 가입 → 초대 코드로 참가 | 참가됨 |
| Riot ID 등록 → "수집 중…" → 5분 안에 티어 | |
| 플레이어 줄 → 그래프 | 1/7/30일 |
| 리그 상세에서 새로고침, `/leagues/3` 주소 직접 입력 | 화면이 그대로 뜸 (404 아님) |
| `https://lpranking.duckdns.org/v3/api-docs` | API 문서가 나오지 않음 (Swagger 꺼짐) |
| 다음 날 서버 로그(`docker logs lpranking`) | 04:00 `닉네임 동기화 완료: …` |

## Ⓚ 8080 규칙 삭제

- `lpranking-app-sg`에서 **사용자 지정 TCP 8080** 규칙을 삭제한다. Spring Boot는 이미 127.0.0.1에만 열려 있어 막혀 있지만, 쓰지 않는 문은 닫아 둔다.
- 이후 Swagger가 필요하면 SSH 터널로만 본다(선택): `ssh -i $key -L 8080:127.0.0.1:8080 ec2-user@<탄력적 IP>` 후 `SWAGGER_ENABLED=true`로 잠깐 켜서 `http://localhost:8080/swagger-ui/index.html`.
