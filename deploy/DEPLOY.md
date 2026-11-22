# LPRanking 1차 배포 안내 (T2-5)

> Spring Boot만 AWS에 올려서 **서버에서 랭크 수집기를 계속 돌리는 것**이 목표다. React 화면·Nginx·HTTPS는 T3-8에서 한다.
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
3. 서버에서 `docker restart lpranking` (또는 10분 기다림) → `docker logs lpranking`에 `랭크 수집 완료: 대상 N명, 저장 N, …, 실패 0`.
4. DB에 쌓였는지 확인한다.

```bash
docker run -it --rm mysql:8.4 mysql -h <RDS 엔드포인트> -u lpranking -p lpranking \
  -e "SELECT player_id, tier, division, lp, score, captured_at FROM rank_snapshots;"
```

---

## 다시 배포할 때

```powershell
# 내 PC
.\gradlew clean bootJar
scp -i $key build\libs\lpranking.jar ec2-user@<퍼블릭 IPv4>:~/lpranking/app/
```

```bash
# 서버 (태그 번호를 하나씩 올린다)
cd ~/lpranking/app
docker build -t lpranking:2 .
docker rm -f lpranking
docker run -d --name lpranking --restart unless-stopped \
  --env-file ~/lpranking/lpranking.env -p 8080:8080 lpranking:2
docker image prune -f
```

## 자주 나는 문제

| 증상 | 원인 | 해결 |
|---|---|---|
| SSH가 안 됨 (멈춤·Timeout) | 집 IP가 바뀌어 보안 그룹 22번 규칙과 다름 | `lpranking-app-sg`의 SSH·8080 규칙을 "내 IP"로 다시 저장 |
| 로그에 `Communications link failure` | EC2에서 RDS로 연결 안 됨 | RDS 보안 그룹에 `lpranking-app-sg` 3306 규칙, `DB_URL`의 엔드포인트 확인 |
| `Access denied for user 'lpranking'` | 계정·비밀번호 불일치 | ⑦의 비밀번호와 `lpranking.env`의 `DB_PASSWORD` 비교 (화면에 출력하지 말고) |
| 컨테이너가 계속 재시작, `docker ps -a`에 `Exited (137)` | 메모리 부족으로 강제 종료 | ⑥의 스왑이 켜졌는지(`free -h`) 확인 |
| 수집 로그에 `Riot API 키가 거부되어` | `RIOT_API_KEY`가 틀리거나 개발 키 | 개인 키로 바꾸고 `docker rm -f` → `docker run` 다시 |
| 앱이 바로 꺼지고 `WeakKeyException` | `JWT_SECRET`이 32바이트보다 짧음 | `openssl rand -base64 32` 값을 그대로 넣었는지 확인 |
| Swagger에서 로그인해도 401 | `COOKIE_SECURE=true`인데 HTTP로 접속 | T3-8(HTTPS) 전까지는 `false` |

## 비용과 정리

- 무료 플랜 크레딧으로 EC2·RDS·퍼블릭 IPv4·스토리지 요금이 차감된다. 콘솔 홈의 **비용 및 사용량**에서 남은 크레딧을 자주 확인한다. RDS가 가장 큰 몫이다.
- 크레딧을 다 쓰거나 기간이 끝나면 무료 플랜 서비스 접근이 끝난다. 계속 운영하려면 그 전에 유료 플랜으로 올릴지 정한다 (올리기 전에 예산 알림 필수).
- 잠깐 멈추려면 EC2·RDS를 **중지**한다. RDS는 중지해도 7일 뒤 자동으로 다시 켜진다.
- 완전히 그만둘 때는 EC2 **종료**, RDS **삭제**(최종 스냅샷 여부 선택), 보안 그룹 삭제.
