# 배포

develop에 push되면 `.github/workflows/deploy.yml`이 백엔드 테스트 → 이미지 빌드 → GHCR push → 서버 배포를 한다.

```
develop push → GitHub Actions ─ 백엔드 테스트 (실패하면 여기서 멈춤)
                              ─ 이미지 빌드 → GHCR (ghcr.io/likelion-backendschool-9th/trendizm-*)
                              ─ ssh -p <SSH 포트> trendizm@trendizm.net → docker compose pull / up -d

브라우저 → https://trendizm.net
        → 서버 nginx (443, certbot 인증서, /etc/nginx/sites-available/trendizm)
        → 127.0.0.1:3013 → proxy (compose 안의 nginx, nginx/proxy.conf)
           ─ /images/, /files/ → 서버 폴더 /home/trendizm/images, /home/trendizm/files (읽기 전용으로 붙여 직접 읽음)
           ─ 그 밖의 경로      → frontend(Next, BFF) → backend → postgres, redis
```

- 접속 주소: https://trendizm.net (DNS A 레코드 `@`·`www` → 서버 탄력적 IP)
- 서버: AWS EC2 `t3.small`, Ubuntu 24.04, 디스크 15GB(gp3, 암호화), 리전 시드니(ap-southeast-2). 새 가입 방식(Free plan)은 한국 주소면 리전이 시드니로 정해진다
- 바깥에서 들어오는 길은 서버 nginx 하나다. compose는 proxy만 `127.0.0.1:3013`에 열고, 나머지는 내부 네트워크에서만 접근한다.
- 테이블은 `ddl-auto: update`로 만든다. 칼럼 이름 변경·삭제는 반영되지 않는다 (아래 "DB 초기화" 참고).
- 배포 중 10~20초 동안 접속이 끊긴다. 시연·검사 시간에는 develop에 머지하지 않는다.

## 서버 구성 (이미 되어 있음, 새로 만들 때는 아래 "새 서버 준비")

| 항목 | 위치 |
|---|---|
| 관리자 계정 | `ubuntu` (EC2 키 페어로만 접속, sudo) |
| 배포 계정 | `trendizm` (비밀번호 로그인 잠금, SSH 키 전용, docker 그룹) |
| 배포 폴더 | `/home/trendizm/trendizm` (`compose.prod.yaml`은 배포 때마다 덮어씀, `.env`는 서버에만) |
| 배포 키 | `/home/trendizm/.ssh/authorized_keys` (`restrict` 옵션: 명령 실행·파일 전송만 허용) |
| 서버 nginx | `/etc/nginx/sites-available/trendizm` → `127.0.0.1:3013`, certbot이 https 부분을 추가함 (자동 갱신). 경로 나누기는 compose의 proxy가 한다 |
| 스왑 | `/swapfile` 2GB (메모리 2GB 보충) |
| 업로드 폴더 | `/home/trendizm/images`, `/home/trendizm/files` (proxy가 `/images/`, `/files/`로 내보냄. 아래 "업로드 폴더" 참고) |

서버 `.env` 항목 (값은 서버에서 `openssl rand -hex`로 만들었다. 채팅·Notion·GitHub에 올리지 않는다):

```
DB_NAME, DB_USERNAME, DB_PASSWORD, JWT_SECRET, COOKIE_SECURE=true
MAIL_HOST, MAIL_USERNAME, MAIL_PASSWORD (회원가입 인증 메일. 아래 "인증 메일 설정")
```

값에 `$`가 들어가면 docker compose가 변수로 읽어 값이 바뀐다. 영문·숫자만 쓴다.

## GitHub 설정 (이미 되어 있음)

Settings → Environments → `production` (Deployment branches: `develop`만)의 Environment secrets:

- `DEPLOY_SSH_KEY`: 배포 전용 개인키 전체
- `DEPLOY_KNOWN_HOSTS`: `trendizm.net ssh-ed25519 ...` (서버의 `/etc/ssh/ssh_host_ed25519_key.pub` 앞 두 칸에 도메인을 붙인 값. 가짜 서버 접속 방지)
  - SSH 포트가 바뀌어도 그대로 둔다. 22번이 아닌 포트로 접속할 때 ssh는 `[trendizm.net]:<포트>` 항목을 먼저 찾고, 없으면 이 항목으로 확인한다.
- `DEPLOY_SSH_PORT`: 서버 SSH 포트 번호. 저장소에는 번호를 적지 않는다.
- GitHub Actions 서버의 IP는 매번 바뀌어서 보안 그룹의 SSH는 전체(0.0.0.0/0)에 연다. 비밀번호 로그인은 꺼져 있고(`sshd -T`의 `passwordauthentication no`), 배포 키는 `restrict`로 포트 포워딩·터미널을 막는다.

저장소 Secrets가 아니라 Environment Secrets에 둔다. 저장소 Secrets는 아무 브랜치의 워크플로나 읽을 수 있다.

## 새 서버 준비

2026-12-15에 옛 서버(강사님 서버)에서 AWS EC2로 옮길 때 한 순서다. 서버를 새로 만들거나 각자 따로 배포할 때 그대로 따라 한다.

### 1. EC2와 도메인

| 항목 | 값 |
|---|---|
| AMI | Ubuntu Server 24.04 LTS, 64비트(x86). 이름에 "Pro"가 없는 것 (Pro는 시간당 요금이 더 비싸다) |
| 인스턴스 유형 | `t3.small` (메모리 2GB). `t3.micro`(1GB)는 컨테이너 5개에 부족하다 |
| 키 페어 | ED25519, `.pem`. 관리자(`ubuntu`) 접속용. 다시 받을 수 없으니 안전한 곳에 한 부 보관한다 |
| 보안 그룹 | SSH(0.0.0.0/0), HTTP, HTTPS |
| 스토리지 | 15GB gp3, 암호화(기본 키 `aws/ebs`, 추가 비용 없음) |
| 고급 → 크레딧 사양 | **표준(Standard)**. 기본값 Unlimited는 CPU를 많이 쓰면 크레딧 밖 요금이 붙는다 |
| 고급 → 종료 방지 | 활성화. "종료 시 삭제: 예"라 실수로 종료하면 디스크(DB)도 지워진다 |

- 탄력적 IP를 할당해 인스턴스에 연결한다. 연결하지 않은 탄력적 IP도 요금이 붙는다.
- 도메인 DNS에서 A 레코드 `@`(빈칸)·`www`를 탄력적 IP로 바꾼다(TTL 600). 새로 추가하지 말고 있던 줄을 고친다.
- 로드밸런서, NAT 게이트웨이, Elastic Beanstalk 고가용성처럼 켜 두기만 해도 과금되는 자원은 만들지 않는다.

### 2. 서버 기본 설정 (관리자 `ubuntu`)

```bash
sudo sshd -T | grep -E 'passwordauthentication|permitrootlogin'   # no / without-password

sudo apt update && sudo apt -y upgrade
sudo apt -y install nginx certbot python3-certbot-nginx acl ca-certificates curl
# Docker: 공식 문서의 Ubuntu apt 저장소 방식으로 docker-ce, docker-compose-plugin 설치

# 스왑 2GB
sudo fallocate -l 2G /swapfile && sudo chmod 600 /swapfile
sudo mkswap /swapfile && sudo swapon /swapfile
echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab

# 배포 계정 (compose.prod.yaml의 /home/trendizm 경로와 맞춘다)
sudo adduser --disabled-password --gecos "" trendizm
sudo usermod -aG docker trendizm
sudo -u trendizm mkdir -p /home/trendizm/trendizm/nginx /home/trendizm/.ssh
sudo -u trendizm chmod 700 /home/trendizm/.ssh
```

- ufw는 켜지 않는다. 보안 그룹이 그 역할을 하고, compose는 proxy만 `127.0.0.1`에 연다.

### 3. 배포 키

로컬에서 배포 전용 키를 만들고, 공개키를 `restrict`와 함께 등록한다. 관리자 키와 섞지 않는다.

```bash
# 로컬
ssh-keygen -t ed25519 -f ~/trendizm-deploy -C trendizm-deploy -N ""
# 서버: /home/trendizm/.ssh/authorized_keys에 "restrict <공개키 한 줄>" (소유자 trendizm, 권한 600)
# 로컬에서 확인: 빈 컨테이너 목록과 ok가 나오면 된다
ssh -i ~/trendizm-deploy trendizm@<도메인> 'docker ps && echo ok'
```

- `restrict`는 명령 실행과 `scp`는 막지 않고, 포트 포워딩·터미널을 막는다. 그래서 DB 도구(DBeaver)의 SSH 터널은 관리자 키로 연다.
- 위 "GitHub 설정"의 secret 3개를 넣은 뒤 로컬의 개인키는 지운다.

### 4. 서버 nginx와 HTTPS

```bash
sudo tee /etc/nginx/sites-available/trendizm > /dev/null <<'EOF'
server {
    listen 80;
    server_name trendizm.net www.trendizm.net;
    client_max_body_size 11m;

    location / {
        proxy_pass http://127.0.0.1:3013;
        proxy_http_version 1.1;
        proxy_set_header Host $host;
        # nginx/proxy.conf의 요청 제한과 백엔드 ClientIp가 이 값을 사용자 IP로 믿는다
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $remote_addr;
        proxy_set_header X-Forwarded-Proto $scheme;
    }
}
EOF
sudo ln -sf /etc/nginx/sites-available/trendizm /etc/nginx/sites-enabled/trendizm
sudo rm -f /etc/nginx/sites-enabled/default
sudo nginx -t && sudo systemctl reload nginx

# DNS가 탄력적 IP를 가리킨 뒤
sudo certbot --nginx -d trendizm.net -d www.trendizm.net
```

- `X-Real-IP`를 빠뜨리면 모든 사용자가 같은 IP로 보여 로그인·메일 요청 제한이 사이트 전체에 걸린다.
- 알림 SSE는 proxy가 `X-Accel-Buffering: no`를 넘겨서 서버 nginx에 따로 설정하지 않는다.

### 5. 데이터 옮기기

옛 서버에서 앱을 멈추고(DB·Redis는 켜 둠) 백업한다. `docker compose exec -T` 명령은 `< /dev/null`을 붙인다. 붙이지 않으면 키보드 입력을 기다리며 멈춘다.

```bash
# 옛 서버 (trendizm 계정, ~/trendizm)
docker compose -f compose.prod.yaml stop proxy frontend backend
docker compose -f compose.prod.yaml exec -T postgres psql -U <DB_USERNAME> -d <DB_NAME> -Atc \
  "select (select count(*) from users),(select count(*) from memes),(select count(*) from embeddings)" < /dev/null
docker compose -f compose.prod.yaml exec -T postgres pg_dump -U <DB_USERNAME> -d <DB_NAME> -Fc < /dev/null > ~/trendizm-backup/db.dump
tar -C /home/trendizm -czf ~/trendizm-backup/data.tgz images files python   # .py는 저장소에 없고 여기에만 있다
cp ~/trendizm/.env ~/trendizm-backup/env && chmod 600 ~/trendizm-backup/env
```

새 서버(관리자 `ubuntu`)에서 복원한다. 백업은 로컬을 거쳐 `scp`로 옮기고 `sha256sum`으로 확인한다.

```bash
sudo tar -C /home/trendizm -xzpf data.tgz
sudo chown -R trendizm: /home/trendizm/images /home/trendizm/files /home/trendizm/python
sudo setfacl -R -m u:100:rwX,d:u:100:rwX /home/trendizm/images /home/trendizm/files
sudo setfacl -R -m u:100:rwX,d:u:100:rwX,d:u:trendizm:rwX /home/trendizm/python/cache
sudo install -o trendizm -g trendizm -m 600 env /home/trendizm/trendizm/.env   # 도메인이 바뀌면 SITE_URL도 넣는다
# compose.prod.yaml, nginx/ 도 /home/trendizm/trendizm 아래에 둔다(첫 배포 때 워크플로가 덮어쓴다)

# ubuntu는 /home/trendizm에 들어갈 수 없어서 trendizm으로 실행한다
sudo -u trendizm bash -c "cd /home/trendizm/trendizm && docker compose -f compose.prod.yaml up -d postgres"
sudo -u trendizm bash -c "cd /home/trendizm/trendizm && docker compose -f compose.prod.yaml exec -T postgres \
  sh -c 'pg_restore -U \"\$POSTGRES_USER\" -d \"\$POSTGRES_DB\" --no-owner --exit-on-error'" < db.dump
# 행 수가 옛 서버와 같은지 확인한다
```

- 백엔드·프론트 이미지는 비공개 GHCR이라 손으로 받지 않는다. secret을 바꾼 뒤 Actions(Deploy)가 올린다.
- Redis(로그인 상태)는 옮기지 않는다. 사용자는 한 번 다시 로그인한다.
- `.env`의 `JWT_SECRET`을 옛 서버 접속자가 알 수 있다면 새 값으로 바꾼다.

## 서버 접속

```bash
ssh -i <관리자 키(.pem)> ubuntu@trendizm.net   # 관리자. 배포 키는 restrict라 터미널이 열리지 않는다
sudo -u trendizm docker compose -f /home/trendizm/trendizm/compose.prod.yaml ps
sudo -u trendizm docker compose -f /home/trendizm/trendizm/compose.prod.yaml logs --tail 50 backend
```

이미지가 비공개라서 서버에서 손으로 `docker compose pull`을 하면 권한 오류가 난다. 다시 배포하려면 Actions에서 실행한다.

## 자주 하는 일

| 상황 | 방법 |
|---|---|
| 다시 배포 | Actions → Deploy → Run workflow |
| 이전 버전으로 되돌리기 | Actions → Deploy에서 정상이던 실행을 열고 Re-run all jobs (그 커밋으로 다시 빌드·배포) |
| 새 기능에 환경변수(API 키 등)가 필요 | `compose.prod.yaml`의 해당 서비스 `environment`에 추가하고, 서버 `.env`에 값을 넣는다. 값은 서버에서 직접 입력한다 |
| https 대신 http로 접속해야 하는 환경 | 서버 `.env`의 `COOKIE_SECURE=false` (https에서 false면 보안이 약해지므로 운영에서는 쓰지 않는다) |

### DB 초기화

`ddl-auto: update`는 칼럼 이름을 바꾸면 새 칼럼만 만들고 옛 칼럼(`NOT NULL`)을 남겨 저장이 실패할 수 있다. 운영 데이터가 없는 동안은 DB를 지우고 다시 만든다. 회원·데이터가 모두 지워진다.

```bash
cd /home/trendizm/trendizm
sudo -u trendizm docker compose -f compose.prod.yaml stop backend
sudo -u trendizm docker compose -f compose.prod.yaml rm -sf postgres
sudo -u trendizm docker volume rm trendizm_postgres-data
```

그다음 Actions에서 다시 배포한다. Redis(로그인 상태)는 그대로 두므로 기존 토큰은 재발급 때 회원이 없어 실패하고, 다시 로그인하면 된다.

배포가 끝나면 아래 SQL을 다시 실행한다. ddl-auto는 테이블만 다시 만들고, 넣어 둔 데이터와 DB 규칙(CHECK, 부분 유니크)은 만들지 않는다.

1. [사용자화 정보 질문](#사용자화-정보-질문-142-배포-뒤-한-번)
2. [포인트 DB 안전장치](#포인트-db-안전장치-9-2026-12-09-적용함) (새 DB라 1번 확인은 건너뛰어도 된다)
3. [피드 수집 파이프라인](#피드-수집-파이프라인-12)의 5번 클러스터 초기값 (1번 질문을 넣은 뒤)

### pgvector 이미지로 바꾼 뒤 (#65)

DB 이미지를 `postgres:17.11-alpine`에서 `pgvector/pgvector:0.8.7-pg17-bookworm`(PostgreSQL 17.12)으로 바꿨다. 같은 17 버전이라 데이터 폴더는 그대로 쓴다.
다만 alpine(musl)과 Debian(glibc)은 문자열 정렬 규칙이 달라서, 텍스트 칼럼 인덱스(UNIQUE 포함)를 다시 만들어야 한다. 한 번만 하면 된다.
alpine은 정렬 규칙 버전을 남기지 않아서 이미지를 바꿔도 PostgreSQL이 경고하지 않는다. 그대로 두면 인덱스 순서가 어긋나 같은 단어·출처가 중복 저장되거나 단어 조회가 문서를 못 찾을 수 있으니 반드시 한다.

운영 (배포 전 백업 → 배포 → 인덱스 재생성):

```bash
# 1. 배포(develop 머지) 전에 백업. 파일은 서버의 trendizm 계정 폴더에 남는다
sudo -u trendizm sh -c "docker exec trendizm-postgres-1 sh -c 'pg_dump -U \"\$POSTGRES_USER\" \"\$POSTGRES_DB\"' > /home/trendizm/backup-before-pgvector.sql"
# 백업 파일이 비어 있지 않은지 확인
sudo -u trendizm ls -l /home/trendizm/backup-before-pgvector.sql
```

DB 사용자·이름은 컨테이너 안의 환경 변수(`POSTGRES_USER`, `POSTGRES_DB`)를 쓴다. 배포가 끝나면 DB 도구(DBeaver 등)로 접속해 아래를 실행한다.

```sql
-- 2. 인덱스 재생성 (DB 이름은 .env의 DB_NAME). 배포 직후 바로 한다
REINDEX DATABASE trendizm;
-- 확인: 오류 없이 끝나면 인덱스 순서가 정상이다 (REINDEX 전에는 "item order invariant violated"가 난다)
CREATE EXTENSION IF NOT EXISTS amcheck;
SELECT bt_index_check('uk_memes_word_source_url', true);
-- 3. 벡터 확장 켜기 (#65 PR 1부터는 백엔드가 시작할 때 자동으로 한다)
CREATE EXTENSION IF NOT EXISTS vector;
-- 확인: 0.8.7이 나오면 된다
SELECT extversion FROM pg_extension WHERE extname = 'vector';
```

로컬 (둘 중 하나):

```bash
# 로컬 데이터가 필요 없으면: DB·Redis 볼륨을 지우고 새로 만든다 (회원가입부터 다시)
docker compose down -v
docker compose up -d

# 로컬 데이터를 남기려면: 이미지만 바꾸고 인덱스를 다시 만든다
docker compose pull
docker compose up -d
docker compose exec postgres sh -c 'psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" -c "REINDEX DATABASE \"$POSTGRES_DB\";"'
```

`./gradlew test`는 H2로 돌아서 이 변경과 관계없다.

### AI 켜기 (#65)

AI(Gemini) 호출은 서버 `.env`의 `TRENDIZM_AI_ENABLED`가 `true`이고 `GEMINI_API_KEY`도 있을 때만 한다. 기본은 꺼져 있다. 유료라 호출마다 비용이 드니 켜기 전에 팀에 알린다.

켜져 있으면 밈 의견이 바뀌거나 숨김이 풀릴 때 그 밈의 임베딩을 다시 만든다(내용이 그대로면 다시 호출하지 않는다). 벡터 칼럼과 인덱스는 백엔드가 시작할 때 만든다.

```bash
# 1. 서버 .env에 추가하거나 바꾼다
TRENDIZM_AI_ENABLED=true
GEMINI_API_KEY=<AI Studio에서 받은 키>
# 2. 백엔드만 다시 띄운다 (.env는 컨테이너를 새로 만들 때 읽는다)
sudo -u trendizm docker compose -f /home/trendizm/trendizm/compose.prod.yaml up -d backend
```

챗봇은 질문 하나에 Gemini를 2~3번 부른다(이어지는 질문이면 다시 쓰기, 질문 임베딩, 답변). 회원 한 명이 하루에 30번까지 질문할 수 있고, 서버 `.env`의 `TRENDIZM_CHAT_DAILY_LIMIT`로 바꾼다.

서버 전체로도 답변 모델(Flash Lite) 호출을 하루 400번까지만 쓴다(`TRENDIZM_CHAT_GLOBAL_DAILY_LIMIT`). 계정을 여러 개 만들어도 Gemini 하루 한도를 넘지 않게 하기 위해서다.
- 질문 수가 아니라 호출 수다. 새 질문은 1번(답변), 이어지는 질문은 2번(다시 쓰기 + 답변)으로 센다. 질문 수로 세면 이어지는 질문만 하는 계정이 많을 때 실제 호출이 2배까지 갈 수 있다.
- 400은 무료 등급 Gemini 3.5 Flash Lite 하루 500번에 여유 0.8을 곱한 값이다. 유료 등급으로 바꾸면 비용에 맞춰 이 값만 바꾼다.
  - 위의 "2~3번"에 들어가는 질문 임베딩은 다른 모델(Gemini Embedding)이라 한도(무료 하루 1,000번)를 따로 쓰고 여기서 세지 않는다.
- 시작할 때 호출 수를 미리 쓰고, 실제로 부르지 않은 만큼은 끝날 때 돌려준다. 임베딩·DB 오류나 답변 전 정지처럼 Flash Lite를 부르기 전에 끝나면 줄지 않는다.
- Gemini 하루 한도에 맞춰 태평양 시간 날짜로 센다(한국 오후 4~5시에 다시 채워진다). 회원별 30번은 한국 자정 기준 그대로다.
- 다 쓰면 챗봇이 "오늘 받을 수 있는 AI 질문이 모두 찼어요"라고 안내한다(`CHAT_SERVICE_LIMIT_EXCEEDED`, 429). 회원 질문 수는 줄지 않는다.

켜기 전에 있던 밈은 관리자 백필 API로 한 번 채운다. 한 번에 최대 100개를 처리하고(밈 하나당 Gemini 1회), 응답의 `nextAfterId`가 `null`이 될 때까지 그 값을 `afterId`로 넘겨 다시 부른다.

```
POST /api/admin/lookup/embeddings/backfill?afterId=0&limit=50   (관리자 로그인 필요)
→ { "processed": 50, "nextAfterId": 123 }
```

끄려면 `TRENDIZM_AI_ENABLED=false`로 바꾸고 같은 방법으로 백엔드를 다시 띄운다. 저장된 임베딩은 남는다.

### AI 판단 보조 켜기 (#60 4번)

밈 문서의 의견이 바뀌면 AI(Flash Lite)가 부적절한지 검토해 관리자 밈 등록 관리의 "AI 확인 필요"에 표시한다. AI는 표시만 하고 경고·숨김은 관리자가 정한다.
위의 `TRENDIZM_AI_ENABLED`와 함께 검토 스위치도 켜야 한다. 기본은 꺼져 있어서, AI 기능을 켠 서버에 배포해도 이 스위치를 켜기 전에는 검토하지 않는다.

```bash
# 1. 서버 .env에 추가한다(TRENDIZM_AI_ENABLED=true, GEMINI_API_KEY도 있어야 한다)
TRENDIZM_AI_ANALYSIS_ENABLED=true
TRENDIZM_AI_ANALYSIS_DAILY_LIMIT=50   # 하루 검토 수. 없으면 50
# 2. 백엔드만 다시 띄운다
docker compose -f compose.prod.yaml up -d backend
```

- 하루 검토 수(기본 50번)는 **챗봇과 같은 서버 전체 하루 400번(`TRENDIZM_CHAT_GLOBAL_DAILY_LIMIT`)을 나눠 쓴다.** 검토를 50번 쓰면 그날 챗봇이 쓸 수 있는 호출은 그만큼 줄어든다. 날짜는 챗봇과 같이 태평양 시간으로 센다.
- 하루 몫을 다 쓰면 남은 문서는 대기로 두고, 매일 17:10(한국 시간)에 스케줄러가 이어서 검토한다.
- 켜기 전에 있던 밈은 관리자 API로 검토 대기열에 넣는다. 한 번에 최대 100개를 넣고(이미 검토한 문서는 뺀다), 실제 검토는 하루 몫 안에서 한다. 응답의 `nextAfterId`가 `null`이 될 때까지 그 값을 `afterId`로 넘겨 다시 부른다.

```
POST /api/admin/memes/ai-backfill?afterId=0&limit=100   (관리자 로그인 필요)
→ { "queued": 100, "nextAfterId": 123 }
```

끄려면 `TRENDIZM_AI_ANALYSIS_ENABLED=false`로 바꾸고 백엔드를 다시 띄운다. 이미 남은 검토 결과는 그대로 보인다.

### 인증 메일 설정

회원가입은 이메일 인증번호를 확인해야 할 수 있다. 서버 `.env`의 `MAIL_HOST`가 비어 있으면 메일을 보내지 않고 인증번호를 백엔드 로그에만 남기므로 **운영에서는 아무도 가입할 수 없다**. 이 기능이 배포되기 전에 아래를 먼저 해 둔다.

1. 보내는 Gmail 계정에서 2단계 인증을 켜고 앱 비밀번호(16자리)를 만든다. 비밀번호는 채팅·PR·커밋에 적지 않는다.
   Google은 `abcd efgh ijkl mnop`처럼 네 글자마다 띄어 보여 주는데, `.env`에는 띄어쓰기 없이 16자로 넣는다.
2. 서버에서 메일 포트가 열려 있는지 확인한다.
   ```bash
   timeout 5 bash -c '</dev/tcp/smtp.gmail.com/587' && echo OPEN || echo BLOCKED
   ```
3. 서버 `.env`에 추가하고 백엔드만 다시 띄운다.
   ```bash
   MAIL_HOST=smtp.gmail.com
   MAIL_USERNAME=<보내는 Gmail 주소>
   MAIL_PASSWORD=<앱 비밀번호>
   # .env는 컨테이너를 새로 만들 때 읽는다
   sudo -u trendizm docker compose -f /home/trendizm/trendizm/compose.prod.yaml up -d backend
   ```
4. 가입 화면에서 내 메일로 인증번호를 받아 본다. 백엔드 로그에 `메일 설정(trendizm.mail.host)이 없어` 경고가 보이면 설정이 들어가지 않은 것이다.

발송 제한: 같은 이메일은 1분에 한 번·하루 5번, 서버 전체는 하루 400건(Gmail 하루 한도보다 낮게). 인증 상태는 Redis에만 있고 DB에는 남지 않는다.
비밀번호 찾기 메일도 같은 설정으로 보낸다(서버 전체 하루 400건에 같이 센다). 메일 속 링크의 사이트 주소는 `.env`의 `SITE_URL`이고, 없으면 `https://trendizm.net`이다(compose.prod.yaml). 도메인을 바꿀 때만 넣는다.

### 사용자화 정보 질문 (#142 배포 뒤 한 번)

가입 후 취향 입력 화면의 질문 10개와 선택지는 DB에 직접 넣는다. 넣지 않으면 그 화면에 "질문을 불러오지 못했어요"가 뜬다.
내용은 `backend/src/main/resources/db/further-questions.sql`이다(로컬은 `data.example.sql`에 같은 내용이 있다).
배포하면 백엔드가 켜지면서 테이블이 생기므로, 배포가 끝난 뒤에 실행한다. 다시 실행해도 중복되지 않는다.
SQL 파일은 백엔드 jar 안에 들어 있어서 서버에 따로 복사하지 않고 꺼내 쓴다.

```bash
sudo -u trendizm sh -c "docker exec trendizm-backend-1 unzip -p /app/app.jar BOOT-INF/classes/db/further-questions.sql \
  | docker exec -i trendizm-postgres-1 sh -c 'psql -v ON_ERROR_STOP=1 -U \"\$POSTGRES_USER\" -d \"\$POSTGRES_DB\"'"

# 확인: 10 / 116 / 10 이 나오면 된다
sudo -u trendizm docker exec trendizm-postgres-1 sh -c 'psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" -tc "SELECT (SELECT count(*) FROM further_questions), (SELECT count(*) FROM further_question_options), (SELECT count(*) FROM user_profile_attributes)"'
```

질문 문구를 고칠 때는 같은 방법으로 `UPDATE`를 실행한다(이 파일은 이미 있는 행을 바꾸지 않는다). 운영에서 고친 내용은 SQL 파일과 `data.example.sql`에도 반영해 둔다.

### 포인트 DB 안전장치 (#9, 2026-12-09 적용함)

포인트 지갑 잔액 0 이상, 충전 한 건에 지급 한 번, 후기 하나에 보상 한 번을 DB 규칙(CHECK, 부분 유니크)으로도 막는다.
코드에서도 막고 있지만, 코드를 잘못 고치거나 DB를 직접 고쳐도 잘못된 값이 들어가지 않게 하는 마지막 안전장치다.
ddl-auto로는 생기지 않으므로 직접 실행한다. 내용은 `backend/src/main/resources/db/point-constraints.sql`이다. 다시 실행해도 된다(이미 있으면 건너뛴다).
운영에는 이미 적용했다. DB를 새로 만들었을 때(서버를 한 번 켜서 테이블이 생긴 뒤)만 다시 실행한다.

```bash
# 1) 규칙을 어기는 데이터가 없는지 먼저 확인한다(셋 다 0건이어야 한다)
sudo -u trendizm docker exec trendizm-postgres-1 sh -c 'psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" -c "SELECT count(*) FROM point_wallets WHERE balance < 0;"'
sudo -u trendizm docker exec trendizm-postgres-1 sh -c 'psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" -c "SELECT charge_id, count(*) FROM point_histories WHERE type = '"'"'CHARGE'"'"' GROUP BY charge_id HAVING count(*) > 1;"'
sudo -u trendizm docker exec trendizm-postgres-1 sh -c 'psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" -c "SELECT rating_id, count(*) FROM point_histories WHERE type = '"'"'REWARD'"'"' GROUP BY rating_id HAVING count(*) > 1;"'

# 2) 규칙을 건다(SQL 파일은 백엔드 jar 안에 있다)
sudo -u trendizm sh -c "docker exec trendizm-backend-1 unzip -p /app/app.jar BOOT-INF/classes/db/point-constraints.sql \
  | docker exec -i trendizm-postgres-1 sh -c 'psql -v ON_ERROR_STOP=1 -U \"\$POSTGRES_USER\" -d \"\$POSTGRES_DB\"'"

# 3) 확인: 1 | 2 가 나오면 된다(CHECK 1개, 인덱스 2개)
#    2)는 psql의 종료 코드만 보여서, jar에서 파일을 못 꺼내도 오류 없이 끝난다. 이 숫자로 실제로 걸렸는지 본다
sudo -u trendizm docker exec trendizm-postgres-1 sh -c 'psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" -tc "SELECT (SELECT count(*) FROM pg_constraint WHERE conname = '"'"'ck_point_wallets_balance_non_negative'"'"'), (SELECT count(*) FROM pg_indexes WHERE indexname IN ('"'"'uk_point_histories_charge_once'"'"', '"'"'uk_point_histories_reward_once'"'"'))"'
```

되돌릴 때: `ALTER TABLE point_wallets DROP CONSTRAINT ck_point_wallets_balance_non_negative;`, `DROP INDEX uk_point_histories_charge_once;`, `DROP INDEX uk_point_histories_reward_once;`

### 순위 썸네일 파이프라인 키 (#6)

관리자 API `POST /api/admin/rankings/snapshots-ranked?platform={플랫폼}`은 그 플랫폼 링크의 썸네일 주소를 플랫폼마다 정해진 파이프라인 파일로 찾는다. 백엔드가 플랫폼의 키 설정(서버 `.env` → `compose.prod.yaml`의 환경 변수)을 읽고, 파이프라인 파일을 실행할 때 같은 이름의 환경 변수로 넘긴다. 이미 파일이 있는 링크는 다시 찾지 않는다.

| 플랫폼 | 파이프라인 파일 | 키 설정 |
| --- | --- | --- |
| YouTube | `youtube_ranking_links_snapshots.py` (YouTube Data API `videos.list`) | `PLATFORM_YOUTUBE_DATA_API_KEY` |
| Instagram | `instagram_ranking_links_snapshots.py` | `RANKING_PLATFORM_KEY` |
| TikTok | `tiktok_ranking_links_snapshots.py` (Instagram과 같은 키) | `RANKING_PLATFORM_KEY` |

Python 폴더는 저장소 루트의 `python/`과 같은 구조이고, 순위 파이프라인과 수집 결과는 저장소와 이미지에 넣지 않는다(`.gitignore`의 `/python/*`. 저장소에는 피드 수집 파이프라인 `python/feed/feed_pipeline.py`만 있다). 팀에서 따로 받아 서버 `/home/trendizm/python`에 두면 백엔드 컨테이너의 `/data/python`으로 읽기 전용 연결된다(`compose.prod.yaml`의 `TRENDIZM_PYTHON_PIPELINE_DIR`).

| 서버 경로 | 쓰는 곳 |
| --- | --- |
| `/home/trendizm/python/ranking/youtube/youtube_ranking_links_snapshots.py` | YouTube 썸네일 받아오기(`POST /api/admin/rankings/snapshots-ranked?platform=youtube`) |
| `/home/trendizm/python/ranking/instagram/instagram_ranking_links_snapshots.py` | Instagram 썸네일 받아오기(`POST /api/admin/rankings/snapshots-ranked?platform=instagram`) |
| `/home/trendizm/python/ranking/tiktok/tiktok_ranking_links_snapshots.py` | TikTok 썸네일 받아오기(`POST /api/admin/rankings/snapshots-ranked?platform=tiktok`) |
| `/home/trendizm/python/cache/ranking_{플랫폼}_{YYYYMMDD}_{HHmmss}/ranking_{플랫폼}.csv` | 관리자 화면의 '서버에서 최신 스냅샷 가져오기'(`GET /api/admin/rankings/server`). 이름의 날짜·시각이 가장 늦은 폴더를 쓴다 |

파일이나 키가 없어도 백엔드는 시작한다(경고 로그). 파이프라인 파일이나 키가 없으면 썸네일 받아오기는 실패로 남고, 수집 결과 폴더가 없으면 가져오기는 "서버에 가져올 순위 CSV가 없습니다"(404)로 끝난다.

```bash
# 1. Python 폴더를 서버에 둔다 (컨테이너 사용자 uid 100이 읽을 수 있으면 된다. 기본 권한 파일 644, 폴더 755로 충분하다)
#    폴더 없이 배포하면 Docker가 root 소유 빈 폴더로 만든다. 그때는 sudo chown -R trendizm: /home/trendizm/python 뒤에 복사한다
sudo -u trendizm mkdir -p /home/trendizm/python/ranking/youtube /home/trendizm/python/ranking/instagram /home/trendizm/python/ranking/tiktok /home/trendizm/python/cache
sudo -u trendizm cp youtube_ranking_links_snapshots.py /home/trendizm/python/ranking/youtube/
sudo -u trendizm cp instagram_ranking_links_snapshots.py /home/trendizm/python/ranking/instagram/
sudo -u trendizm cp tiktok_ranking_links_snapshots.py /home/trendizm/python/ranking/tiktok/
#    수집 결과는 폴더째 복사한다. 예: sudo -u trendizm cp -r ranking_instagram_20261201_111323 /home/trendizm/python/cache/
# 2. 서버 .env에 추가한다
PLATFORM_YOUTUBE_DATA_API_KEY=<YouTube Data API 키>
RANKING_PLATFORM_KEY=<기타 플랫폼 서비스 키>
# 3. 백엔드만 다시 띄운다 (.env는 컨테이너를 새로 만들 때 읽는다)
sudo -u trendizm docker compose -f /home/trendizm/trendizm/compose.prod.yaml up -d backend
```

### 피드 수집 파이프라인 (#12)

관리자 API `POST /api/admin/feeds`는 순위 링크 중 아직 피드에 없는 영상을 모아 피드(`feeds`)와 클러스터(`clusters`, `feed_clusters`)로 저장한다. 백엔드가 `python/feed/feed_pipeline.py`를 실행하고, 파이프라인이 영상 정보를 모은 뒤 Gemini로 영상을 분석해 결과 폴더(`/home/trendizm/python/cache/feeds_{YYYYMMDD}_{HHmmss}`)에 `feed.csv`와 썸네일을 남기면, 백엔드가 그것을 저장하고 썸네일을 `/home/trendizm/images/feeds`(주소 `/images/feeds/**`)로 복사한다. 몇 시간 걸릴 수 있어서 요청은 시작 직후 202로 끝나고, 진행 상황은 `GET /api/admin/feeds/status`로 본다. 관리자 화면 버튼은 아직 없다.

| 플랫폼 | 영상 정보 | 키 설정 | 요금(영상 1,000건, 2026-12-06 확인) |
| --- | --- | --- | --- |
| YouTube | YouTube Data API `videos.list` (영상은 받지 않고 Gemini가 주소로 본다) | `PLATFORM_YOUTUBE_DATA_API_KEY` | 무료 할당량(50건에 1단위) |
| Instagram | Instagram·TikTok 호출 코드(`python/feed/other_sources.py`, 저장소에 없음) | `RANKING_PLATFORM_KEY` | 약 $0.28 |
| TikTok | Instagram·TikTok 호출 코드(위와 같음) | `RANKING_PLATFORM_KEY` | 약 $1.29 |
| X | X API `GET /2/tweets` | `PLATFORM_X_BEARER_TOKEN` | $5.00 |
| (분석) | Gemini `gemini-3.5-flash-lite` | `GEMINI_API_KEY` (`TRENDIZM_GEMINI_API_KEY`) | 영상 1초에 입력 약 90토큰. 10분 넘는 영상은 앞 3분만 넘겨 1건에 약 1.6만 토큰 |

10분 넘는 영상은 전체를 보지 않는다. 앞 3분 안에 영상 속 미리보기 구간("미리보기", "영상 요약" 같은 안내나 본편 장면을 짧게 이어 붙인 구간)이 있으면 그 구간까지만 보고, 없으면 게시물 제목·설명만 보고 판단한다. 무엇을 근거로 했는지는 결과 폴더 `analysis.json`의 `basis`(`video`·`preview`·`description`)에 남고, 미리보기로 봤으면 그 근거(`preview_evidence`)와 끝 시각(`preview_end`)도 남는다. 판단은 Gemini가 해서 가끔 틀린다(연출한 도입부나 제목 화면을 미리보기로 보는 등).

실제로 든 토큰·요금은 결과 폴더의 `summary.json`에 남는다. 처리하지 못한 영상(비공개·삭제·사진 게시물 등)은 `errors.json`에 이유가 있고, 다음 수집 때 다시 시도한다. Gemini 분석 결과는 `cache/feed_analysis_cache.jsonl`에 영상마다 한 줄씩 덧붙여 남아서, 중간에 멈춰 다시 실행해도 이미 분석한 영상은 다시 분석하지 않는다. `TRENDIZM_AI_ENABLED` 스위치와 관계없이 Gemini 키만 있으면 돈다.

첫 배포 전에 운영 DB의 `feeds`가 비어 있는지 확인한다. 이번 배포에서 `feeds`에 NOT NULL 칼럼이 생기는데, `ddl-auto: update`는 행이 있는 테이블에 NOT NULL 칼럼을 추가하지 못한다(로그에 오류만 남고 앱은 뜬다).

```bash
# 0이어야 한다. 테이블이 아직 없다는 오류(relation "feeds" does not exist)도 괜찮다
sudo -u trendizm docker exec trendizm-postgres-1 sh -c 'psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" -tc "SELECT count(*) FROM feeds"'
```

```bash
# 1. 파이프라인 파일을 둔다. feed_pipeline.py는 저장소에 있고, Instagram·TikTok 호출 코드(other_sources.py)는 저장소에 없다.
#    other_sources.py가 없으면 Instagram·TikTok 영상만 처리하지 못한 영상(errors.json)으로 남고 나머지는 그대로 돈다
sudo -u trendizm mkdir -p /home/trendizm/python/feed /home/trendizm/python/cache
sudo -u trendizm cp python/feed/feed_pipeline.py /home/trendizm/python/feed/
sudo -u trendizm cp <other_sources.py 경로> /home/trendizm/python/feed/
#    other_sources.py는 저장소에 없어 리뷰를 거치지 않으므로, 복사한 파일이 검토한 파일과 같은지 해시로 확인한다(아래 값과 같아야 한다)
sha256sum /home/trendizm/python/feed/other_sources.py
# 2. cache는 백엔드 컨테이너(uid 100)가 결과를 쓴다. compose.prod.yaml이 이 폴더만 쓰기 가능으로 다시 연결한다.
#    d:u:trendizm은 컨테이너가 만든 결과 폴더를 trendizm 계정도 정리할 수 있게 한다
sudo setfacl -m u:100:rwx,d:u:100:rwx,d:u:trendizm:rwx /home/trendizm/python/cache
# 3. 서버 .env에 추가한다 (RANKING_PLATFORM_KEY, PLATFORM_YOUTUBE_DATA_API_KEY, GEMINI_API_KEY는 이미 있다)
PLATFORM_X_BEARER_TOKEN=<X API Bearer 토큰>
# 4. 백엔드만 다시 띄운다
sudo -u trendizm docker compose -f /home/trendizm/trendizm/compose.prod.yaml up -d backend
# 5. 클러스터 초기값(회원 취향 선택지 이름)을 넣는다. 위 "사용자화 정보 질문"을 넣은 뒤, 첫 수집 전에 한 번 실행한다.
#    다시 실행해도 중복되지 않는다. 확인: SELECT count(*) FROM clusters 가 0보다 크면 된다
sudo -u trendizm sh -c "docker exec trendizm-backend-1 unzip -p /app/app.jar BOOT-INF/classes/db/feed-clusters.sql \
  | docker exec -i trendizm-postgres-1 sh -c 'psql -v ON_ERROR_STOP=1 -U \"\$POSTGRES_USER\" -d \"\$POSTGRES_DB\"'"
```

`other_sources.py`는 `RANKING_PLATFORM_KEY`를 받아 백엔드 컨테이너 안에서 실행되는데 저장소에 없어 PR 리뷰를 거치지 않는다. 그래서 검토한 파일의 SHA-256을 아래에 남기고, 배포할 때 위 `sha256sum` 결과와 비교한다. 다르면 배포하지 않는다. 파일을 바꾸면 다시 검토한 뒤 이 값을 고친다.

- `other_sources.py` SHA-256 (2026-12-08): `a011a565ad9d149af4c34e3ce08cc19bdc513819f840db6e7b684491200b7ffd`

클러스터 초기값은 로그인 회원의 피드 목록에 회원이 고른 취향과 이름이 같은 클러스터의 피드를 함께 보여 주는 데 쓴다. 새 클러스터는 모두 비공개라서, 모든 사람의 피드 목록에 보이려면 관리자가 공개로 바꿔야 한다. 공개 클러스터가 하나도 없으면 피드 목록은 503 `FEED_NOT_OPEN`이다.

피드 수집은 영상마다 Gemini가 고른 요소(클러스터) 3~15개에 연관도(1~100)를 매기고, 연관도가 높은 10개까지 저장한다(`feed_clusters.relevance`). 수집 때 Gemini에 기존 클러스터 이름을 최근 것부터 넘겨, 뜻이 같은 요소에는 같은 이름을 쓰게 한다.

실행은 관리자 계정으로 로그인한 브라우저의 개발자 도구 콘솔에서 한다(Next 서버가 로그인 쿠키를 토큰으로 바꿔 백엔드에 넘긴다).

```js
await (await fetch('/api/admin/feeds', { method: 'POST' })).json()        // 시작. 이미 돌고 있으면 409 FEED_COLLECT_RUNNING
await (await fetch('/api/admin/feeds/status')).json()                     // 진행 상황
// 클러스터 공개·비공개. 없는 id가 있으면 400 FEED_CLUSTER_NOT_FOUND이고 아무것도 바꾸지 않는다
const post = (url, body) => fetch(url, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) })
await (await post('/api/admin/feeds/clusters/open', { clusterIds: [1, 2] })).json()
await (await post('/api/admin/feeds/clusters/close', { clusterIds: [2] })).json()
```

클러스터 id는 클러스터 목록에서 찾는다(관리자 화면은 아직 없다). 한 페이지에 50개씩 id가 큰 것부터 나오고, 클러스터마다 공개 피드 수(`feedCount`)가 붙는다.

```js
// public: true(공개만)·false(비공개만)·생략(전체), query: 이름 일부(대소문자 무시), page: 0부터
await (await fetch('/api/admin/feeds/clusters?public=false&query=' + encodeURIComponent('회') + '&page=0')).json()
```

로그인 회원이 피드를 누르면 Redis에 모았다가(같은 피드를 2초 안에 다시 누른 것은 세지 않는다), 5분 동안 누르지 않으면 피드 페이지를 떠났다고 보고 DB(`feed_clicks`)에 옮긴 뒤 그 회원의 관심 클러스터(`user_clusters`)를 다시 계산한다. 1분마다 확인하고, 회원이 피드 목록 첫 페이지를 다시 열 때도 바로 반영한다. Redis는 AOF로 저장하므로 백엔드나 Redis를 다시 띄워도 반영 전 클릭이 남는다.

개인화 목록은 회원 클러스터 중 열린 클러스터(공개 클러스터와 회원 취향과 이름이 같은 클러스터)만 쓴다. 누른 피드로 계산하면 아직 공개하지 않은 클러스터도 회원 클러스터에 들어오는데, 공개하기 전에는 목록에 쓰이지 않고, 관리자가 클러스터를 닫으면 바로 모든 회원의 개인화 목록에서도 빠진다. 클릭 기록(`feed_clicks`)은 마지막으로 누른 지 90일이 지나면 매일 새벽 4시 40분에 지우고, 탈퇴 회원을 익명화할 때 그 회원의 `feed_clicks`·`user_clusters`를 지운다.

- 파이프라인이 기다리는 시간은 `trendizm.feed.pipeline.timeout`(기본 6시간)이다. 넘기면 Python에 SIGTERM을 보내 Instagram·TikTok 호출 코드가 시작한 실행을 중단하고 실패로 남긴다.
- 백엔드를 다시 띄우면 진행 중이던 수집은 멈춘다(상태는 IDLE로 돌아간다). 그때까지 분석한 결과는 `feed_analysis_cache.jsonl`에 남아 있다.
- 결과 폴더는 지우지 않는다. 영상 파일은 분석이 끝나면 지우고, 썸네일과 CSV만 남는다.

피드 썸네일 폴더(`/home/trendizm/images/feeds`)에는 `feeds.thumbnail`에 없는 파일이 남을 수 있다(썸네일을 복사한 뒤 피드 저장이 실패한 경우 등). `/api/admin/feeds/thumbnails/cleanup`을 GET으로 부르면 폴더에 파일은 있는데 `feeds.thumbnail`에는 없는 파일을 알려 주고(지우지 않는다), POST로 부르면 그 파일을 지운다. 숨긴 피드의 썸네일은 지우지 않는다. 피드 수집 중에는 둘 다 409 `FEED_COLLECT_RUNNING`이다.

```js
await (await fetch('/api/admin/feeds/thumbnails/cleanup')).json()                     // 테이블에 없는 파일 → { fileCount, orphanCount, files }
await (await fetch('/api/admin/feeds/thumbnails/cleanup', { method: 'POST' })).json()  // 지우기(되돌릴 수 없다) → { fileCount, deletedCount, deleted, failed }
```

## 업로드 폴더

사용자가 올린 이미지·파일은 컨테이너 밖의 서버 폴더에 두고, compose의 proxy(nginx)가 직접 내보낸다. 다시 배포해도 파일이 남는다. 저장 규칙은 루트 `AGENTS.md`의 "업로드 파일"을 따른다.

| 주소 | 서버 폴더 | backend 컨테이너 안 경로 (쓰기) | proxy 컨테이너 안 경로 (읽기 전용) |
|---|---|---|---|
| `/images/**` | `/home/trendizm/images` | `/data/images` | `/srv/images` |
| `/files/**` | `/home/trendizm/files` | `/data/files` | `/srv/files` |

밈 문서 썸네일은 이미지 폴더 아래 `thumbs`(`/home/trendizm/images/thumbs`, 주소 `/images/thumbs/**`)에 저장한다. 피드 썸네일은 따로 `feeds`(`/home/trendizm/images/feeds`, 주소 `/images/feeds/**`)에 저장한다. 둘 다 이미지 폴더의 하위 폴더라 볼륨·nginx 설정을 따로 두지 않는다.

backend 컨테이너 안 경로는 `compose.prod.yaml` backend의 `volumes`로 연결하고, `environment`의 `TRENDIZM_UPLOAD_IMAGE_DIR`, `TRENDIZM_UPLOAD_FILE_DIR`로 백엔드에 알려 준다. proxy 컨테이너 안 경로는 proxy의 `volumes`에 읽기 전용(`:ro`)으로 연결하고 `nginx/proxy.conf`의 `alias`로 쓴다.

### 폴더와 권한 (되어 있음)

```bash
# 폴더는 trendizm 소유로 만든다 (root로 만들면 trendizm 계정과 백엔드가 쓰지 못한다)
sudo -u trendizm mkdir -p /home/trendizm/images /home/trendizm/files
sudo -u trendizm chmod 755 /home/trendizm/images /home/trendizm/files
# 백엔드 컨테이너 사용자(app, uid 100)가 쓸 수 있게 한다. 서버에서 uid 100은 다른 이름(예: dhcpcd)으로 보인다
sudo -u trendizm setfacl -m u:100:rwx,d:u:100:rwx /home/trendizm/images /home/trendizm/files
```

- 확인: `sudo getfacl -n /home/trendizm/images`에 `user:100:rwx`, `default:user:100:rwx`가 나오면 된다(`-n`은 이름 대신 숫자로 보여 준다).
- ACL은 uid 100 기준이다. 백엔드 Dockerfile에서 `app` 사용자의 uid가 바뀌면 저장이 Permission denied로 실패한다.
- proxy(nginx, uid 101)는 두 폴더를 컨테이너에 붙여 읽는다. 폴더(755)와 파일에 다른 사용자 읽기(r)가 있으면 된다. 붙이는 일은 Docker(root)가 하므로 홈 폴더(`/home/trendizm`) 권한은 상관없다.
- `/home/trendizm`은 `drwxr-x---`로 둔다(`o+x`를 주지 않는다). `o+x`가 있으면 홈 아래에서 다른 계정도 읽을 수 있는 파일은 경로만 알면 읽힌다. 서버 nginx는 이 폴더를 읽지 않는다.

### proxy(nginx) 설정

서버 nginx(`/etc/nginx/sites-available/trendizm`)는 https와 `127.0.0.1:3013` 전달만 하고, 그 포트를 compose의 proxy 컨테이너가 받아 경로를 나눈다. 경로 설정을 저장소(`nginx/proxy.conf`)에서 관리하려는 것이다.

- 설정 파일은 저장소의 `nginx/proxy.conf`다. 배포 워크플로가 서버의 `/home/trendizm/trendizm/nginx/`로 복사하고, 배포 끝에 `nginx -t`로 검사한 뒤 다시 읽는다(`nginx -s reload`). 설정이 틀리면 배포가 실패하고, 돌고 있는 nginx는 예전 설정을 그대로 쓴다.
- 서버에서 `nginx/proxy.conf`를 직접 고치지 않는다. 다음 배포 때 덮어쓴다.
- `/images/`, `/files/`는 proxy가 직접 응답해서 `next.config.ts`의 보안 헤더가 붙지 않는다. 필요한 헤더(SVG 스크립트 막기, `/files/`는 항상 내려받기)는 `proxy.conf`의 `location`에 직접 넣는다.
  - 사용자가 올린 HTML이 우리 도메인에서 열리면, 그 안의 스크립트가 로그인한 사용자의 쿠키로 BFF(`/api/**`)를 부를 수 있다. 그래서 `/files/`는 항상 내려받기로 보낸다.
- 요청 크기는 서버 nginx의 `client_max_body_size 11m`이 먼저 막는다. 11MB보다 큰 업로드가 필요하면 서버 nginx 설정을 바꾼다. proxy는 20MB로 두어 그보다 먼저 막지 않는다.
- proxy 로그의 `the "user" directive makes sense only if the master process runs with super-user privileges` 경고는 root가 아닌 사용자(uid 101)로 돌려서 나오는 것이라 무시한다.

확인 (배포 뒤 서버에서):

```bash
# proxy가 떠 있고 127.0.0.1:3013을 proxy가 받는지
sudo -u trendizm docker compose -f /home/trendizm/trendizm/compose.prod.yaml ps proxy frontend

# 백엔드 사용자(uid 100)로 두 폴더에 시험 파일을 쓴다 (업로드와 같은 길: backend → 서버 폴더 → proxy)
sudo -u trendizm docker exec trendizm-backend-1 sh -c 'echo ok > /data/images/upload-test.txt && echo "<h1>x</h1>" > /data/files/upload-test.html && echo written'
curl -sI https://trendizm.net/images/upload-test.txt   # 200, Content-Security-Policy: sandbox, x-nextjs-* 헤더 없음
curl -sI https://trendizm.net/files/upload-test.html   # 200, Content-Type: application/octet-stream, Content-Disposition: attachment
curl -sI --path-as-is 'https://trendizm.net/images../files/upload-test.html'   # 404여야 한다 (alias 밖이 열리지 않았는지)
sudo -u trendizm docker exec trendizm-backend-1 rm /data/images/upload-test.txt /data/files/upload-test.html

# 밈 문서 썸네일 폴더에 쓸 수 있는지 (백엔드가 시작할 때 thumbs를 만든다)
sudo -u trendizm docker exec trendizm-backend-1 sh -c 'touch /data/images/thumbs/.write-test && rm /data/images/thumbs/.write-test && echo ok'
```

`--path-as-is`가 없으면 curl이 `..`를 먼저 지워 버려서 상위 폴더 확인이 되지 않는다.

| 결과 | 원인 | 확인 |
|---|---|---|
| `x-nextjs-*` 헤더가 붙은 404 | proxy가 아니라 frontend가 받았다(proxy가 없는 예전 compose로 떠 있음) | 위 `ps`에 proxy가 있는지 |
| 쓰기에서 `Permission denied` | ACL이 없거나 backend uid가 100이 아님 | `getfacl /home/trendizm/images`, `docker exec trendizm-backend-1 id` |
| 403 | proxy(uid 101)가 파일을 읽지 못함 | `ls -l /home/trendizm/images` 파일 권한 끝자리에 `r`이 있는지 |
| 502 | frontend가 아직 안 떴거나 멈춤 | `docker compose ... logs --tail 50 frontend proxy` |

### 인증 API 요청 횟수 제한

proxy(nginx)가 IP별로 인증 API 요청 수를 제한한다(`nginx/proxy.conf`의 `limit_req`). 넘으면 429와 `{"code":"TOO_MANY_REQUESTS"}`를 돌려준다.

| 주소 | IP별 제한 | 막으려는 것 |
|---|---|---|
| `/api/auth/login`, `/api/auth/restore` | 1분 20번 (한 번에 11번까지 몰려도 받음) | 비밀번호 대입 |
| `/api/auth/email-verification`, `/api/auth/password-reset` | 1분 6번 (한 번에 5번) | 남의 재설정 링크 무효로 만들기, 메일 하루 상한 소진(늦추기만 함) |
| `/api/auth/check-email`, `/api/auth/check-nickname` | 1분 60번 (한 번에 31번) | 가입 여부 대량 조회 |

- "한 번에 N번"은 `burst` + 1이다. `burst`는 첫 요청에 더해 받는 수다.
- 메일 제한은 하루 상한 소진을 막지 못하고 늦추기만 한다(`limit_req`는 1분에 1번, 하루 1,440번보다 느리게 둘 수 없다). 그래서 하루 수는 백엔드가 IP별로 센다: 가입 인증번호와 비밀번호 찾기를 합쳐 **한 IP 하루 50번**(`EmailVerificationServiceImpl.DAILY_MAIL_REQUESTS_PER_IP`), 넘으면 429 `{"code":"MAIL_IP_LIMIT"}`. 서버 전체 하루 상한은 400통이라 한 IP가 다 쓰지 못한다(#163).
- IP는 proxy가 `X-Real-IP`를 `$remote_addr`로 다시 써서 BFF에 넘기고(`nginx/frontend-proxy.inc`), BFF가 백엔드에 그대로 넘긴다(`frontend/app/api/[...path]/route.ts`). 백엔드는 바깥에 포트를 열지 않아 이 길로만 요청이 온다. 헤더가 없으면(로컬 실행) IP별 하루 제한은 건너뛴다.

사용자 IP는 서버 nginx가 덮어써서 넘기는 `X-Real-IP`로 안다(서버 nginx 설정의 `proxy_set_header X-Real-IP $remote_addr`). 서버 nginx 설정이 바뀌어 이 헤더가 빠지면 모든 요청이 같은 IP(Docker 내부 주소)로 보여 한꺼번에 막히므로(nginx 제한과 백엔드의 IP별 하루 50번 모두), 그때는 이 제한을 먼저 확인한다.
발표장처럼 여러 명이 한 IP로 접속하면 제한에 걸릴 수 있다. 휴대폰 데이터도 통신사가 여러 사용자에게 공인 IP 하나를 같이 쓰게 하는 경우가 많다(CGNAT).
- nginx 제한에 막히면 proxy 로그에 `limiting requests`가 남는다: `sudo -u trendizm docker compose -f /home/trendizm/trendizm/compose.prod.yaml logs --tail 50 proxy`
- 백엔드의 IP별 하루 한도에 막히면 backend 로그에 `메일 요청 IP별 하루 한도(50번)에 막힘: {IP}`가 남는다(`logs --tail 200 backend`)
- backend 로그에 `메일 요청에 사용자 IP(X-Real-IP)가 없거나`가 보이면 IP를 넘기는 길이 끊겨 IP별 하루 제한이 꺼진 것이다(서버를 켠 뒤 한 번만 남긴다). 메일 요청에 catch-all이 아닌 전용 BFF route를 만들면 `x-real-ip`도 넘겨야 한다

### 썸네일 옮기기 (#106 배포 뒤 한 번)

#106 전에는 썸네일을 도커 볼륨(`trendizm_thumbnail-data`)에 저장했다. DB에는 파일명만 있어서, 볼륨의 파일을 `/home/trendizm/images/thumbs`로 옮기지 않으면 기존 밈 문서의 썸네일이 모두 깨진다(`/api/lookup/memes/thumbnails/{파일명}`이 404).
배포(`up -d --remove-orphans`)는 compose 파일에서 빠진 볼륨을 지우지 않으므로, 배포가 끝난 뒤에 옮긴다.

```bash
# 백엔드가 시작할 때 thumbs를 만든다. 백엔드 사용자(uid 100)가 쓸 수 있는지 먼저 확인한다 (default ACL을 물려받았는지)
sudo getfacl -n /home/trendizm/images/thumbs   # user:100:rwx 가 있어야 한다
sudo -u trendizm docker volume ls | grep thumbnail   # trendizm_thumbnail-data 가 남아 있어야 한다

# 지금 쓰는 백엔드 이미지로, 백엔드 사용자(uid 100)가 볼륨의 파일을 thumbs로 복사한다. 이미 있는 파일은 덮어쓰지 않는다(-n)
IMAGE=$(sudo -u trendizm docker inspect --format '{{.Config.Image}}' trendizm-backend-1)
sudo -u trendizm docker run --rm --user 100 --entrypoint sh \
  -v trendizm_thumbnail-data:/from:ro -v /home/trendizm/images/thumbs:/to \
  "$IMAGE" -c 'cp -n /from/* /to/; ls /from | wc -l; ls /to | wc -l'   # 두 숫자가 같으면 된다
```

확인: 밈 문서 응답의 `thumbnail` 파일명 하나로 `curl -I https://trendizm.net/images/thumbs/<파일명>`(proxy가 배포된 뒤)과 `curl -I https://trendizm.net/api/lookup/memes/thumbnails/<파일명>`이 모두 200이면 된다.
며칠 써 보고 문제가 없으면 볼륨을 지운다: `sudo -u trendizm docker volume rm trendizm_thumbnail-data`

## 확인

```bash
# Java4Shell 플래그 (UseBASE64Intrinsics = false 와 {environment}가 나오면 적용)
sudo -u trendizm docker compose -f /home/trendizm/trendizm/compose.prod.yaml exec backend \
  sh -c 'java -XX:+PrintFlagsFinal -version 2>/dev/null | grep UseBASE64Intrinsics'
```
