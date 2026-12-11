# LPRanking

[![CI](https://github.com/limjunhee/lpranking/actions/workflows/ci.yml/badge.svg)](https://github.com/limjunhee/lpranking/actions/workflows/ci.yml)

친구들끼리 리그를 만들고 리그 오브 레전드 Riot ID를 등록하면, 서버가 솔로랭크 정보를 5분마다 모아 리그 순위를 보여 주는 서비스입니다.

랭킹 방식은 리그마다 원하는 대로 고를 수 있습니다. **주간 점수 상승량**으로 "이번 주에 누가 제일 열심히 올렸나"를 겨루거나, **티어 랭킹**으로 지금 누가 가장 높은 티어인지 살펴볼 수 있습니다.

- 친구용 비공개 서비스입니다. AWS(시드니 리전)에서 운영 중이며, Riot 개인 키 정책에 맞춰 주소는 공개하지 않습니다.
- **본인 동의 후 등록**: Riot ID는 본인이 직접 등록하거나, 본인에게 동의를 받은 경우에만 등록합니다.

## 주요 기능

- 회원가입·로그인 (JWT, httpOnly 쿠키)
- **다크 / 라이트 모드** (기본 다크, 위쪽 🌙/☀️ 버튼, 고른 모드는 브라우저에 기억)
- 리그 만들기(1인 최대 5개): 이름, 랭킹 방식(주간 상승량 / 티어), 공개 여부, 공개 리그의 참가 방식(바로 참가 / 승인 후 참가)을 고르고, 리그장이 나중에 바꿀 수 있음
- 8자리 초대 코드로 참가(리그장은 코드를 새로 만들어 예전 코드를 막을 수 있음), 또는 **리그 찾기**에서 공개 리그를 둘러보고(순위표·그래프 읽기 전용) 바로 참가하거나, 승인 후 참가 리그는 참가 신청 → 리그장이 승인·거절
- 멤버 카드: 리그 멤버 목록, 리그장에게는 대기 중인 참가 신청과 승인·거절 버튼, 멤버 내보내기(차단 선택)·리그장 넘기기·차단 해제 (내 리그 목록에도 "참가 신청 N" 표시)
- 리그 나가기 (리그장은 다른 멤버에게 리그장을 넘긴 뒤 나가거나 리그 삭제). 리그 삭제·나가기·멤버 내보내기·플레이어 삭제는 경고 창으로 한 번 더 확인
- Riot ID 등록 (`이름#태그`, 리그당 최대 20명)
- 5분마다 솔로랭크 자동 수집, 값이 바뀔 때만 기록
- 주간 랭킹: 월요일 00:00(한국 시간) 기준 점수 상승량 순위 (티어 랭킹 리그는 현재 티어 순서, 상승량도 함께 표시). 티어 옆에 Riot 공식 티어 엠블럼, Riot ID 옆에 OP.GG·LOL.PS 전적 검색 버튼(새 탭)
- **지난 기록**: 매주 월요일 00:05에 지난주 순위표를 확정해 저장하고, 순위표 위 [이번 주] [지난 기록] 탭에서 주별로 넘겨 봄 (서버가 꺼져 있던 주는 켤 때 채움)
- **명예의 전당**: 주간 상승량 1위(상승량이 0보다 클 때, 공동 우승 포함)의 우승 횟수 순위, 역대 최고 상승, 주별 우승 기록
- 플레이어별 점수 이력 그래프 (1일 / 7일 / 30일)
- 매일 04:00 닉네임(Riot ID) 동기화

## 화면

| 로그인 | 내 리그 |
|---|---|
| ![로그인](images/login.png) | ![내 리그](images/leagues.png) |

| 리그 상세 (주간 랭킹) | 점수 이력 그래프 |
|---|---|
| ![리그 상세](images/league-detail.png) | ![이력 그래프](images/history.png) |

> 다크 모드 화면입니다(기본값). 초대 코드는 알파벳/숫자가 포함된 랜덤 8자리 문자열로 이루어집니다.
> (등록된 Riot ID는 제 계정입니다.)

## 기술 스택

| 구분 | 사용 기술 |
|---|---|
| 백엔드 | Java 25, Spring Boot 4.1.2 (Web MVC, Data JPA, Security, Validation), jjwt 0.13.0, springdoc-openapi 3.1.1 |
| DB | MySQL 8 (운영: Amazon RDS) |
| 프론트엔드 | React 19.3.1, Vite 8.3.6, react-router 8.5.1, axios 1.21.0, Tailwind CSS 4.3.5, Recharts 3.10.1 |
| 외부 API | Riot Games API (Account-V1, League-V4) |
| 배포 | AWS EC2(Amazon Linux 2023, t3.micro) + Docker, Nginx, Let's Encrypt, Amazon RDS |
| 테스트 | JUnit 5, MockMvc + Spring Security Test, `MockRestServiceServer`, 로컬 MySQL 테스트 DB |

## 아키텍처

```mermaid
flowchart LR
    U["사용자 브라우저"] -- "HTTPS 443" --> N

    subgraph EC2["AWS EC2"]
        N["Nginx<br/>React 빌드 파일 응답<br/>/api/* 만 전달"]
        subgraph D["Docker 컨테이너"]
            S["Spring Boot<br/>127.0.0.1:8080"]
            C["랭크 수집기<br/>5분마다"]
            R["닉네임 동기화<br/>매일 04:00"]
        end
        N -- "/api/*" --> S
    end

    S --> DB[("Amazon RDS<br/>MySQL")]
    C --> DB
    R --> DB
    C -- "솔로랭크 조회" --> RIOT["Riot Games API"]
    R -- "PUUID로 Riot ID 조회" --> RIOT
    S -- "Riot ID 등록" --> RIOT
```

- 화면과 API가 **같은 주소(같은 출처)**에서 나옵니다. 개발 중에는 Vite 프록시가, 운영에서는 Nginx가 `/api` 요청을 Spring으로 넘깁니다. 그래서 CORS 설정이 필요 없습니다.
- Spring은 서버 안(`127.0.0.1`)에만 열려 있어 밖에서는 Nginx를 거쳐야만 API에 닿습니다.
- RDS는 EC2의 보안 그룹에서 오는 연결만 받습니다.

### 백엔드 패키지

```
io.github.limjunhee.lpranking
├── auth        회원가입·로그인·로그아웃·내 정보
├── user        사용자 엔티티
├── league      리그 생성·참가·조회·삭제, 권한 검사
├── player      Riot ID 등록·해제, 플레이어·랭크 스냅샷
├── ranking     주간 랭킹, 점수 이력
├── collector   랭크 수집기, PUUID 재조회, 닉네임 동기화
├── riot        Riot API 클라이언트, 재시도 정책
└── global      보안(JWT 필터), 예외 처리, 설정
```

### API

| 메서드 | 주소 | 설명 |
|---|---|---|
| POST | `/api/auth/signup` | 회원가입 |
| POST | `/api/auth/login` · `/api/auth/logout` | 로그인(쿠키 발급) · 로그아웃 |
| GET | `/api/auth/me` | 내 정보 |
| POST | `/api/leagues` | 리그 만들기 |
| POST | `/api/leagues/join` | 초대 코드로 참가 |
| GET | `/api/leagues` · `/api/leagues/{leagueId}` | 내 리그 목록 · 리그 상세 (공개 리그는 멤버가 아니어도 읽기 전용) |
| PUT | `/api/leagues/{leagueId}/settings` | 리그 설정 변경: 이름·랭킹 방식·공개 여부·참가 방식 (리그장만) |
| GET | `/api/leagues/public?q=&page=0` | 리그 찾기: 공개 리그 최신순 20개씩, 이름 검색 |
| POST | `/api/leagues/{leagueId}/join` | 공개 리그 바로 참가 (초대 코드 없이, 승인 후 참가 리그는 403) |
| POST · DELETE | `/api/leagues/{leagueId}/join-requests` · `/join-requests/me` | 참가 신청 · 신청 취소 (승인 후 참가 공개 리그) |
| GET | `/api/leagues/{leagueId}/join-requests` | 대기 중인 참가 신청 목록 (리그장만) |
| POST · DELETE | `/api/leagues/{leagueId}/join-requests/{requestId}/approve` · `/join-requests/{requestId}` | 참가 신청 승인 · 거절 (리그장만) |
| GET | `/api/leagues/{leagueId}/members` | 멤버 목록 (멤버만, 리그장 먼저) |
| DELETE | `/api/leagues/{leagueId}/members/me` | 리그 나가기 (리그장 제외) |
| PUT | `/api/leagues/{leagueId}/owner` | 리그장 넘기기 (리그장만, 받는 사람은 멤버, 받는 사람의 리그 5개 제한 확인) |
| DELETE | `/api/leagues/{leagueId}/members/{userId}?ban=` | 멤버 내보내기 (리그장만, 그 사람이 등록한 Riot ID는 남음). `ban=true`면 차단까지 |
| POST | `/api/leagues/{leagueId}/invite-code` | 초대 코드 새로 만들기 (리그장만, 예전 코드는 바로 404) |
| GET · DELETE | `/api/leagues/{leagueId}/bans` · `/bans/{userId}` | 차단 목록 · 차단 해제 (리그장만). 차단된 사람은 초대 코드·참가하기·참가 신청 모두 403 |
| DELETE | `/api/leagues/{leagueId}` | 리그 삭제 (리그장만) |
| POST | `/api/leagues/{leagueId}/players` | Riot ID 등록 |
| DELETE | `/api/leagues/{leagueId}/players/{playerId}` | 플레이어 해제 (리그장만) |
| GET | `/api/leagues/{leagueId}/ranking` | 주간 랭킹 |
| GET | `/api/leagues/{leagueId}/hall-of-fame` | 명예의 전당: 우승 횟수·역대 최고·주별 1위 (확정된 주 결과에서 계산) |
| GET | `/api/leagues/{leagueId}/weekly-results?weekStart=` | 지난 기록: 확정된 한 주의 순위표 (없으면 가장 최근 주, 앞·뒤 주 날짜 포함) |
| GET | `/api/leagues/{leagueId}/players/{playerId}/history?days=7` | 점수 이력 (1~90일) |

에러는 모두 `{ "code": "...", "message": "..." }` 한 가지 형식으로 응답합니다.

## 핵심 설계 결정

### 1. 절대 점수: 티어가 바뀌어도 비교할 수 있게

LP만으로는 상승량을 셀 수 없습니다. 골드 1 99LP에서 플래티넘 4 0LP로 승급하면 LP는 99 → 0으로 줄어듭니다.
그래서 모든 랭크를 하나의 숫자로 바꿉니다.

- 디비전이 있는 티어: `티어 순서 × 400 + 디비전 점수(0~300) + LP`
- 마스터 이상: `2800 + LP` (마스터·그랜드마스터·챌린저는 LP가 이어짐)

골드 1 99LP(1599) → 플래티넘 4 0LP(1600)는 **1점 상승**이 됩니다. 이 경계값들은 단위 테스트로 고정했습니다.

### 2. 값이 바뀔 때만 저장, 승·패까지 비교

5분마다 모든 플레이어를 조회하지만, 마지막 기록과 **티어·디비전·LP·승·패가 모두 같으면 저장하지 않습니다**. 게임을 하지 않는 동안 테이블이 늘지 않습니다.
LP만 비교하지 않는 이유는 한 판 이기고 한 판 지면 LP가 같아질 수 있기 때문입니다. 승·패 수가 바뀌었으면 게임을 한 것이므로 기록합니다.

### 3. PUUID, 대리 키, 닉네임 동기화: 바뀌는 값과 바뀌지 않는 값을 나누기

- Riot ID(`이름#태그`)는 사용자가 언제든 바꿀 수 있습니다. 그래서 수집은 바뀌지 않는 **PUUID**로 합니다.
- 그런데 PUUID는 **API 키마다 다르게 암호화**됩니다. 개발 키에서 개인 키로 바꾸면 저장해 둔 PUUID로는 조회가 안 됩니다.
  - 다른 테이블은 PUUID가 아니라 **대리 키(`player_id`)**로 연결했습니다. 키를 바꾼 뒤 PUUID만 다시 받아 같은 행을 고치면 리그 등록과 랭크 기록은 그대로입니다 (시작할 때 한 번 도는 PUUID 재조회 기능).
- 반대로 Riot ID는 등록할 때 값 그대로라, 닉네임을 바꾼 사람이 옛 이름으로 남습니다. **매일 04:00에 PUUID로 현재 Riot ID를 조회해 바뀐 사람만 고칩니다.**

### 4. Riot API 호출은 트랜잭션 밖에서, 재시도 정책은 부르는 쪽이 정하기

- 외부 API 호출을 DB 트랜잭션 안에서 하면, Riot 응답을 기다리는 동안 DB 연결을 붙잡고 있어 연결이 바닥날 수 있습니다. 그래서 **Riot 호출을 먼저 끝내고**, 저장만 `TransactionTemplate`으로 짧게 묶었습니다.
- 호출 한도(429) 대응은 상황마다 다릅니다.
  - 사용자 요청(Riot ID 등록): 재시도 1번, `Retry-After`가 5초를 넘으면 기다리지 않고 바로 "잠시 후 다시 시도"로 응답합니다.
  - 수집기·동기화: 재시도 3번, `Retry-After`만큼 기다립니다. 플레이어 사이에 1.3초씩 쉬고, `fixedDelay`로 앞 바퀴가 끝난 뒤 5분을 세서 바퀴가 겹치지 않습니다. 수집 간격을 줄여도 1.3초 쉬기가 호출 한도를 지키므로, 간격은 "판이 끝나고 순위에 반영되기까지의 최대 시간"만 바꿉니다.
  - API 키가 거부되면(401·403) 나머지 플레이어도 실패할 게 뻔하므로 그 바퀴를 멈춥니다.
- Riot ID 등록은 **사용자마다 1분에 5번**까지만 Riot을 부릅니다. 한 사람이 연타하거나 없는 ID를 계속 넣어 수집기와 같이 쓰는 호출 한도를 바닥내지 않게 하려는 것입니다. 권한·인원 검사에서 거절된 요청은 Riot을 부르지 않으니 세지 않고, Riot까지 간 요청은 결과와 관계없이 셉니다. 넘으면 Riot 없이 바로 429로 응답합니다. 기록은 서버 메모리에 사용자별 최근 시각만 둡니다(새 라이브러리 없이).

### 5. JWT는 httpOnly 쿠키로, CSRF는 SameSite + 같은 출처로

- 토큰을 `localStorage`에 두면 스크립트 공격(XSS) 한 번에 토큰이 빠져나갑니다. 그래서 **httpOnly 쿠키**에만 담고, 화면은 `/api/auth/me`로 로그인 상태만 확인합니다.
- 쿠키를 쓰면 CSRF를 막아야 합니다. `SameSite=Lax` 쿠키와 같은 출처 구조(Nginx 프록시)로 다른 사이트에서 보낸 변경 요청에는 쿠키가 실리지 않게 했습니다. 운영에서는 `Secure`를 켜서 HTTPS로만 오갑니다.
- 로그인 실패는 이메일이 없든 비밀번호가 틀리든 같은 401이고, **응답 시간도 맞춥니다**. 없는 이메일이면 BCrypt 비교를 건너뛰어 응답이 훨씬 빨랐기 때문에, 시간만 재도 가입 여부를 알 수 있었습니다(타이밍 공격). 지금은 없는 이메일이어도 앱 시작 때 만들어 둔 가짜 해시와 한 번 비교합니다. (로컬 측정 중앙값: 변경 전 113ms 대 9ms → 변경 후 126ms 대 129ms)
- Spring Security는 **허용 목록 방식**입니다. 회원가입·로그인 등 몇 개만 열고 나머지는 모두 로그인이 필요해서, 새로 만든 주소가 실수로 열리지 않습니다.

### 6. 주간 랭킹은 인원과 관계없이 쿼리 3번

플레이어마다 기록을 따로 조회하면 20명이면 60번을 묻게 됩니다(N+1).
리그 플레이어 전체를 대상으로 **최근 기록 / 월요일 이전 마지막 기록 / 이번 주 첫 기록**을 각각 `max`·`min` 서브쿼리 한 번씩, 총 3번으로 가져와 메모리에서 계산합니다.
이번 주 상승량은 `최근 점수 − (월요일 이전 마지막 점수, 없으면 이번 주 첫 점수)`입니다. "지금"은 `Clock` 빈으로 받아서, 테스트에서 "수요일 14:00" 같은 시각을 고정해 검증합니다.

### 7. 배포: Nginx 앞단, Spring은 127.0.0.1에만

- Nginx가 React 빌드 파일을 직접 주고 `/api/`만 Spring으로 넘깁니다. 화면 주소(`/leagues/3`)에서 새로고침해도 `index.html`을 주어 404가 나지 않습니다.
- Spring 컨테이너는 `-p 127.0.0.1:8080:8080`으로 서버 안에서만 엽니다. 보안 그룹에서 8080을 닫은 것과 함께 **두 겹으로** 막습니다.
- 빌드 파일은 이름에 내용 해시가 붙으므로 `/assets/`는 1년 캐시, `index.html`만 `no-cache`로 해서 다시 배포하면 바로 새 화면이 뜹니다.
- HTTPS는 Let's Encrypt(certbot)이고 자동 갱신을 `certbot renew --dry-run`으로 확인했습니다.
- 메모리 1GB 서버라 jar와 화면 모두 PC에서 빌드해 올리고, JVM 힙 상한(`MaxRAMPercentage=70`)·스왑·컨테이너 자동 재시작으로 안정성을 챙겼습니다.

## 트러블슈팅

### 1. 닉네임 박제: 설계 단계에서 찾은 문제
- **문제**: Riot ID를 바꾼 플레이어가 리그에 옛 닉네임으로 계속 표시됩니다.
- **원인**: 수집은 PUUID로만 하고, 닉네임을 다시 읽어 오는 곳이 없었습니다. 키를 교체할 때 쓰는 PUUID 재조회도 저장된 닉네임으로 계정을 찾기 때문에, 닉네임을 바꾼 사람은 실패합니다.
- **해결**: 매일 04:00 PUUID로 현재 Riot ID를 조회해 바뀐 사람만 갱신하는 닉네임 동기화를 추가했습니다. DB의 이름을 일부러 바꾼 뒤 실행해 원래 이름으로 돌아오는 것("변경 1")까지 확인했습니다.

### 2. API 키를 바꾸면 PUUID가 달라짐
- **문제**: Riot의 PUUID는 API 키마다 다르게 암호화됩니다. 24시간짜리 개발 키에서 개인 키로 바꾸면 저장해 둔 PUUID로는 조회가 안 됩니다.
- **해결**: 다른 테이블을 PUUID가 아닌 대리 키로 연결해 두었기 때문에 PUUID만 다시 받으면 됩니다. 시작할 때 한 번 도는 재조회 기능을 환경 변수로 켜고 끌 수 있게 만들고, 같은 계정이 새 키로 이미 등록된 경우(UNIQUE 충돌)는 그 플레이어만 건너뛰게 했습니다.

### 3. 일괄 DELETE 뒤 영속성 컨텍스트에 남은 엔티티
- **문제**: 리그 삭제 테스트에서 `TransientPropertyValueException`이 났습니다.
- **원인**: 참가 기록을 지운 JPQL 일괄 DELETE는 DB만 바꾸고, 메모리(영속성 컨텍스트)에는 지워진 리그를 가리키는 참가 기록이 남아 있었습니다.
- **해결**: `@Modifying(flushAutomatically = true, clearAutomatically = true)`로 DELETE 전후에 메모리를 DB와 맞추고, 리그는 `deleteById`로 지웠습니다. 운영 전에 **테스트가 먼저 찾아낸** 문제입니다.

### 4. EC2에서 RDS 접속이 멈춤
- **문제**: EC2에서 MySQL 접속 명령이 비밀번호를 입력한 뒤 응답 없이 멈췄습니다.
- **원인 찾기**: 비밀번호를 받은 뒤 멈춘다 → 인증이 아니라 **연결** 문제로 좁혔습니다. `/dev/tcp`로 3306 포트를 확인해 보니 닫혀 있었고, DB 보안 그룹에 인바운드 규칙이 하나도 없었습니다.
- **해결**: 3306을 **EC2의 보안 그룹에서 오는 연결만** 받도록 규칙을 추가했습니다. IP 대신 보안 그룹을 소스로 지정해 EC2 주소가 바뀌어도 그대로 동작합니다.

### 5. "배치 전"에 두 가지 뜻이 섞임
- **문제**: 막 등록한 플레이어가 "배치 전"으로 보여, 실제로 배치 전인 사람과 헷갈렸습니다.
- **원인**: 랭킹 응답의 `UNRANKED` 하나가 "아직 한 번도 수집 안 됨"과 "수집했는데 솔로랭크 없음"을 모두 뜻했습니다. 화면에는 둘을 구분할 정보가 없었습니다.
- **해결**: 백엔드에 `PENDING`("수집 중…") 상태를 추가했습니다. 기록이 없고 한 번도 수집되지 않은(`lastFetchedAt` 없음) 경우만 해당합니다. 기록은 있는데 수집 시각만 없는 예전 데이터는 그대로 순위에 들어가도록 테스트로 고정했습니다.

## 테스트

- 백엔드 테스트 299개 (`.\gradlew test`)
- **GitHub Actions CI**: `main`에 푸시하거나 PR을 열면 테스트와 화면 빌드를 자동으로 돌립니다(`.github/workflows/ci.yml`). 테스트 DB(MySQL 8.4)는 실행마다 새로 띄우고 비밀번호도 그때 무작위로 만들어, 저장소에 비밀값이 없습니다. 배포는 아직 손으로 합니다.
- **실제 Riot API는 호출하지 않습니다.** `MockRestServiceServer`로 응답(200, 404, 429 + `Retry-After`, 500 등)을 흉내 내고, 대기는 가짜 `Sleeper`로 바꿔 테스트가 실제로 기다리지 않게 했습니다.
- 수집기·PUUID 재조회·닉네임 동기화처럼 Riot을 부르는 기능은 **설정이 켜져 있을 때만 빈이 만들어지게**(`@ConditionalOnProperty`) 해서, 테스트 중에 외부 호출이 일어날 수 없게 했습니다.
- 서비스·컨트롤러 테스트는 개발 DB와 분리된 MySQL 테스트 DB(`lpranking_test`)에서 돌고, MockMvc에 Spring Security를 그대로 적용해 401·403까지 확인합니다.
- 프론트엔드는 자동 테스트 대신 브라우저 체크리스트로 확인했습니다 (가입·로그인 유지, 리그·초대 코드, 등록 → 수집 중 → 티어, 그래프, 휴대폰 폭 375px).

## 로컬에서 실행하기

### 준비
- JDK 25, Node.js 22.22 이상, MySQL 8

```sql
CREATE DATABASE lpranking DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE DATABASE lpranking_test DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE USER 'lpranking'@'localhost' IDENTIFIED BY '<비밀번호>';
GRANT ALL PRIVILEGES ON lpranking.* TO 'lpranking'@'localhost';
GRANT ALL PRIVILEGES ON lpranking_test.* TO 'lpranking'@'localhost';
```

### 환경 변수
비밀값은 코드나 설정 파일에 쓰지 않고 환경 변수로만 넣습니다.

| 이름 | 설명 |
|---|---|
| `DB_URL` | 예: `jdbc:mysql://localhost:3306/lpranking?serverTimezone=Asia/Seoul&characterEncoding=UTF-8` |
| `DB_USERNAME`, `DB_PASSWORD` | 앱 전용 DB 계정 (root 사용 안 함) |
| `RIOT_API_KEY` | Riot API 키 (https://developer.riotgames.com) |
| `JWT_SECRET` | JWT 서명 키, 32바이트 이상 Base64 (`openssl rand -base64 32`) |
| `COOKIE_SECURE` | 로컬 `false`, HTTPS 운영 `true` |
| `COLLECTOR_ENABLED` | 랭크 수집기·닉네임 동기화 실행 여부 (기본 `false`) |
| `SWAGGER_ENABLED` | API 문서 노출 여부 (기본 `true`, 운영 `false`) |
| `PUUID_REFRESH_ON_STARTUP` | API 키를 바꾼 뒤 한 번만 `true` (기본 `false`) |
| `RIOT_ID_SYNC_CRON` | 닉네임 동기화 시각 (기본 `0 0 4 * * *`) |

### 실행
```powershell
# 백엔드 (위 환경 변수를 설정한 뒤)
.\gradlew bootRun

# 프론트엔드 (다른 터미널)
cd frontend
npm install
npm run dev
```

- 화면: http://localhost:5173 (Vite가 `/api`를 8080으로 넘김)
- API 문서: http://localhost:8080/swagger-ui/index.html
- 테스트: `.\gradlew test` (`DB_PASSWORD` 환경 변수 필요)

### 배포
EC2·RDS 준비부터 Nginx·HTTPS까지의 단계는 [deploy/DEPLOY.md](deploy/DEPLOY.md)에 있습니다.

## 개선할 점

- **시즌 초기화 주의 상승량**: 시즌이 바뀐 주에 배치를 마치면 지난 시즌 점수와 비교되어 상승량이 크게 음수가 될 수 있습니다 (1년에 한 번). 랭크 복귀 시점을 따로 저장하면 막을 수 있습니다.
- **이메일 인증·비밀번호 찾기 없음**: 친구용이라 생략했습니다. 그래서 회원가입은 이미 있는 이메일에 409를 돌려줘 가입 여부를 알 수 있습니다(로그인 쪽은 막음). 공개 전환 때 메일 발송 기능과 함께 이메일 인증·비밀번호 찾기를 넣고, 가입 응답도 "인증 메일을 보냈습니다"로 통일할 수 있습니다.
- **리그 존재 여부 노출**: 없는 리그(404)와 권한 없는 리그(403)를 구분해서 리그 번호가 있는지 드러납니다.
- **자동 배포**: 테스트·빌드는 GitHub Actions로 자동화했지만(CI), 배포는 아직 PC에서 빌드해 `scp`로 올립니다. 배포도 Actions로 옮길 계획입니다(SSH 포트를 넓히지 않도록 AWS SSM 방식).
- **DB 마이그레이션 도구**: 지금은 JPA `ddl-auto=update`입니다. 칸을 바꾸는 일이 늘면 Flyway가 필요합니다.
- **등록 호출 제한의 저장 위치**: 지금은 서버 한 대의 메모리에 셉니다. 서버를 여러 대로 늘리면 서버마다 따로 세므로 Redis 같은 공용 저장소로 옮겨야 합니다. 모든 사용자를 합친 전체 한도도 아직 없습니다.
- **공개 전환**: 지금은 Riot 개인 키로 친구들끼리만 씁니다. 공개 서비스로 열려면 Riot 프로덕션 키 승인이 필요합니다.

---

티어 엠블럼은 Riot 개발자 문서의 공식 파일(`ranked-emblems-latest.zip`)을 작게 줄여 썼고, 아래 문구는 서비스 화면 맨 아래에도 표시합니다.

LPRanking isn't endorsed by Riot Games and doesn't reflect the views or opinions of Riot Games or anyone officially involved in producing or managing Riot Games properties. Riot Games, and all associated properties are trademarks or registered trademarks of Riot Games, Inc.
