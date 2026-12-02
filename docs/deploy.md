# 배포

develop에 push되면 `.github/workflows/deploy.yml`이 백엔드 테스트 → 이미지 빌드 → GHCR push → 서버 배포를 한다.

```
develop push → GitHub Actions ─ 백엔드 테스트 (실패하면 여기서 멈춤)
                              ─ 이미지 빌드 → GHCR (ghcr.io/likelion-backendschool-9th/trendizm-*)
                              ─ ssh trendizm@cloud.newlecture.com → docker compose pull / up -d

브라우저 → https://trendizm.newlecture.com
        → 서버 nginx (443, certbot 인증서, /etc/nginx/sites-available/trendizm)
           ─ /images/, /files/ → 서버 폴더 /home/trendizm/images, /home/trendizm/files (nginx가 직접 읽음)
           ─ 그 밖의 경로      → 127.0.0.1:3013 → frontend(Next, BFF) → backend → postgres, redis
```

- 접속 주소: https://trendizm.newlecture.com
- 바깥에서 들어오는 길은 서버 nginx 하나다. compose는 frontend만 `127.0.0.1:3013`에 열고, 나머지는 내부 네트워크에서만 접근한다.
- 테이블은 `ddl-auto: update`로 만든다. 칼럼 이름 변경·삭제는 반영되지 않는다 (아래 "DB 초기화" 참고).
- 배포 중 10~20초 동안 접속이 끊긴다. 시연·검사 시간에는 develop에 머지하지 않는다.

## 서버 구성 (이미 되어 있음)

| 항목 | 위치 |
|---|---|
| 배포 계정 | `trendizm` (비밀번호 로그인 잠금, SSH 키 전용, docker 그룹) |
| 배포 폴더 | `/home/trendizm/trendizm` (`compose.prod.yaml`은 배포 때마다 덮어씀, `.env`는 서버에만) |
| 배포 키 | `/home/trendizm/.ssh/authorized_keys` (`restrict` 옵션: 명령 실행·파일 전송만 허용) |
| nginx | `/etc/nginx/sites-available/trendizm` → `127.0.0.1:3013`, certbot이 https 부분을 추가함 (자동 갱신) |
| 업로드 폴더 | `/home/trendizm/images`, `/home/trendizm/files` (nginx가 `/images/`, `/files/`로 내보냄. 아래 "업로드 폴더" 참고) |

서버 `.env` 항목 (값은 서버에서 `openssl rand -hex`로 만들었다. 채팅·Notion·GitHub에 올리지 않는다):

```
DB_NAME, DB_USERNAME, DB_PASSWORD, JWT_SECRET, COOKIE_SECURE=true
```

값에 `$`가 들어가면 docker compose가 변수로 읽어 값이 바뀐다. 영문·숫자만 쓴다.

## GitHub 설정 (이미 되어 있음)

Settings → Environments → `production` (Deployment branches: `develop`만)의 Environment secrets:

- `DEPLOY_SSH_KEY`: 배포 전용 개인키 전체
- `DEPLOY_KNOWN_HOSTS`: `cloud.newlecture.com ssh-ed25519 ...` (서버의 `/etc/ssh/ssh_host_ed25519_key.pub`로 만든 값. 가짜 서버 접속 방지)

저장소 Secrets가 아니라 Environment Secrets에 둔다. 저장소 Secrets는 아무 브랜치의 워크플로나 읽을 수 있다.

## 서버 접속

```bash
ssh <개인 계정>@cloud.newlecture.com          # 22번이 막힌 회선(SK 등)은 -p 23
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

켜기 전에 있던 밈은 관리자 백필 API로 한 번 채운다. 한 번에 최대 100개를 처리하고(밈 하나당 Gemini 1회), 응답의 `nextAfterId`가 `null`이 될 때까지 그 값을 `afterId`로 넘겨 다시 부른다.

```
POST /api/admin/lookup/embeddings/backfill?afterId=0&limit=50   (관리자 로그인 필요)
→ { "processed": 50, "nextAfterId": 123 }
```

끄려면 `TRENDIZM_AI_ENABLED=false`로 바꾸고 같은 방법으로 백엔드를 다시 띄운다. 저장된 임베딩은 남는다.

## 업로드 폴더

사용자가 올린 이미지·파일은 컨테이너 밖의 서버 폴더에 두고, 서버 nginx가 직접 내보낸다. 다시 배포해도 파일이 남는다. 저장 규칙은 루트 `AGENTS.md`의 "업로드 파일"을 따른다.

| 주소 | 서버 폴더 | 백엔드 컨테이너 안 경로 |
|---|---|---|
| `/images/**` | `/home/trendizm/images` | `/data/images` |
| `/files/**` | `/home/trendizm/files` | `/data/files` |

밈 문서 썸네일은 이미지 폴더 아래 `thumbs`(`/home/trendizm/images/thumbs`, 주소 `/images/thumbs/**`)에 저장한다.

백엔드 컨테이너 안 경로는 `compose.prod.yaml` backend의 `volumes`로 연결하고, `environment`의 `TRENDIZM_UPLOAD_IMAGE_DIR`, `TRENDIZM_UPLOAD_FILE_DIR`로 백엔드에 알려 준다.

### 폴더와 권한 (되어 있음)

```bash
# 폴더는 trendizm 소유로 만든다 (root로 만들면 trendizm 계정과 백엔드가 쓰지 못한다)
sudo -u trendizm mkdir -p /home/trendizm/images /home/trendizm/files
sudo -u trendizm chmod 755 /home/trendizm/images /home/trendizm/files
# nginx(www-data)가 홈 폴더 안으로 들어갈 수 있게 한다. 목록 보기(r)는 주지 않는다
sudo -u trendizm chmod o+x /home/trendizm
# 백엔드 컨테이너 사용자(app, uid 100)가 쓸 수 있게 한다. 서버에서는 uid 100이 syslog로 보인다
sudo -u trendizm setfacl -m u:100:rwx,d:u:100:rwx /home/trendizm/images /home/trendizm/files
```

- 확인: `namei -l /home/trendizm/images`에서 `trendizm` 줄이 `drwxr-x--x`, `getfacl /home/trendizm/images`에 `user:syslog:rwx`, `default:user:syslog:rwx`가 나오면 된다.
- `/home/trendizm`에 `o+x`를 줬기 때문에, 홈 아래에서 다른 계정도 읽을 수 있는 파일(`-rw-r--r--`)은 경로만 알면 읽힌다. 비밀값이나 DB 백업 파일은 `chmod 600`으로 둔다(`.env`는 600).
- ACL은 uid 100 기준이다. 백엔드 Dockerfile에서 `app` 사용자의 uid가 바뀌면 저장이 Permission denied로 실패한다.

### nginx 설정

`/etc/nginx/sites-available/trendizm`에서 `listen 443`과 `proxy_pass http://127.0.0.1:3013`이 있는 `server` 블록(certbot이 고친 쪽)에 추가한다.
프론트의 `public/images`를 비운 배포(#106)가 끝난 뒤에 적용한다. 먼저 적용하면 그동안 `public/images`에 있던 파일이 404가 난다.

```nginx
# location과 alias 모두 끝에 / 를 붙인다. 하나라도 빠지면 /images../trendizm/.env 같은 요청으로 상위 폴더(/home/trendizm)가 읽힌다
location /images/ {
    alias /home/trendizm/images/;
    add_header X-Content-Type-Options nosniff always;
    # SVG를 주소로 직접 열어도 안의 스크립트가 우리 도메인에서 돌지 않게 한다
    add_header Content-Security-Policy "sandbox" always;
}

location /files/ {
    alias /home/trendizm/files/;
    # 확장자와 상관없이 항상 내려받기로 보낸다 (HTML 파일이 브라우저에서 열리지 않게)
    types { }
    default_type application/octet-stream;
    add_header Content-Disposition "attachment" always;
    add_header X-Content-Type-Options nosniff always;
}
```

- 이 경로는 nginx가 직접 응답해서 `next.config.ts`의 보안 헤더가 붙지 않는다. 필요한 헤더는 위처럼 `location`에 직접 넣는다.
- 사용자가 올린 HTML이 우리 도메인에서 열리면, 그 안의 스크립트가 로그인한 사용자의 쿠키로 BFF(`/api/**`)를 부를 수 있다. 그래서 `/files/`는 항상 내려받기로 보낸다.

적용과 확인:

```bash
sudo nginx -t && sudo systemctl reload nginx

sudo -u trendizm sh -c 'echo ok > /home/trendizm/files/test.txt'
curl -I https://trendizm.newlecture.com/files/test.txt                          # 200, Content-Disposition: attachment
curl -I --path-as-is 'https://trendizm.newlecture.com/images../trendizm/.env'   # 404여야 한다 (상위 폴더가 열리지 않았는지)
sudo -u trendizm rm /home/trendizm/files/test.txt
```

`--path-as-is`가 없으면 curl이 `..`를 먼저 지워 버려서 상위 폴더 확인이 되지 않는다.

#106 배포 뒤에는 백엔드가 이 폴더에 쓴다(밈 문서 썸네일). 쓸 수 있는지 확인한다.

```bash
sudo -u trendizm docker exec trendizm-backend-1 sh -c 'touch /data/images/thumbs/.write-test && rm /data/images/thumbs/.write-test && echo ok'
```

### 썸네일 옮기기 (#106 배포 뒤 한 번)

#106 전에는 썸네일을 도커 볼륨(`trendizm_thumbnail-data`)에 저장했다. DB에는 파일명만 있어서, 볼륨의 파일을 `/home/trendizm/images/thumbs`로 옮기지 않으면 기존 밈 문서의 썸네일이 모두 깨진다(`/api/lookup/memes/thumbnails/{파일명}`이 404).
배포(`up -d --remove-orphans`)는 compose 파일에서 빠진 볼륨을 지우지 않으므로, 배포가 끝난 뒤에 옮긴다.

```bash
# 백엔드가 시작할 때 thumbs를 만든다. 백엔드 사용자(uid 100)가 쓸 수 있는지 먼저 확인한다 (default ACL을 물려받았는지)
getfacl /home/trendizm/images/thumbs        # user:syslog:rwx 가 있어야 한다
sudo -u trendizm docker volume ls | grep thumbnail   # trendizm_thumbnail-data 가 남아 있어야 한다

# 지금 쓰는 백엔드 이미지로, 백엔드 사용자(uid 100)가 볼륨의 파일을 thumbs로 복사한다. 이미 있는 파일은 덮어쓰지 않는다(-n)
IMAGE=$(sudo -u trendizm docker inspect --format '{{.Config.Image}}' trendizm-backend-1)
sudo -u trendizm docker run --rm --user 100 --entrypoint sh \
  -v trendizm_thumbnail-data:/from:ro -v /home/trendizm/images/thumbs:/to \
  "$IMAGE" -c 'cp -n /from/* /to/; ls /from | wc -l; ls /to | wc -l'   # 두 숫자가 같으면 된다
```

확인: 밈 문서 응답의 `thumbnail` 파일명 하나로 `curl -I https://trendizm.newlecture.com/images/thumbs/<파일명>`(위 nginx 설정을 적용한 뒤)과 `curl -I https://trendizm.newlecture.com/api/lookup/memes/thumbnails/<파일명>`이 모두 200이면 된다.
며칠 써 보고 문제가 없으면 볼륨을 지운다: `sudo -u trendizm docker volume rm trendizm_thumbnail-data`

## 확인

```bash
# Java4Shell 플래그 (UseBASE64Intrinsics = false 와 {environment}가 나오면 적용)
sudo -u trendizm docker compose -f /home/trendizm/trendizm/compose.prod.yaml exec backend \
  sh -c 'java -XX:+PrintFlagsFinal -version 2>/dev/null | grep UseBASE64Intrinsics'
```
