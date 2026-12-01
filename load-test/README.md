# 부하 테스트 (k6)

로컬 PC에서 백엔드에 요청을 몰아 보내, 동시 사용자가 늘 때 응답 시간과 실패율이 어떻게 변하는지 본다.
운영 서버에는 돌리지 않는다(실제 사용자가 느려지고 요금이 나온다).

```
k6 (도커) ──요청──▶ 백엔드 (localhost:8080) ──▶ PostgreSQL·Redis (docker compose)
```

| 파일 | 내용 |
|---|---|
| `seed.sql` | 테스트 데이터: 회원 1,000명, 밈 문서 50,000개, 의견 150,000개 |
| `read.js` | 조회 시나리오: 동시 사용자 10 → 50 → 100명. 최근 목록·키워드 검색(없는 키워드 포함)·단어 찾기·문서 상세와 의견 목록 |
| `login.js` | 로그인 시나리오: 초당 5 → 20 → 40건 |
| `stress.js` | 한계 찾기: 쉬지 않고 초당 100 → 300 → 600 → 1000건. read.js와 같은 API를 섞는다. 실패 5%를 넘으면 자동으로 멈춘다 |
| `cleanup.sql` | 테스트 데이터 지우기 |

## 실행 (저장소 루트에서)

명령은 Windows PowerShell 기준이다. 맥·리눅스 터미널은 **백엔드 켜는 명령만 다르고** 나머지(docker 명령)는 그대로 쓴다.

### 1. DB·Redis와 백엔드 켜기

```powershell
docker compose up -d
cd backend
.\gradlew.bat bootRun   # 맥·리눅스: ./gradlew bootRun
```

`Started BackendApplication` 로그가 나오면 다른 터미널을 연다. 백엔드를 처음 켤 때 테이블이 만들어진다.
SQL 로그(`show-sql`, `org.hibernate.SQL: debug`)가 켜져 있으면 결과가 느리게 나오니 끄고 켠다.

### 2. 테스트 데이터 넣기

```powershell
docker cp load-test/seed.sql trendizm-postgres:/tmp/seed.sql
docker exec trendizm-postgres sh -c 'psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" -v ON_ERROR_STOP=1 -1 -f /tmp/seed.sql'
```

마지막에 `1000 | 50000 | 150000`이 나오면 된다. 다시 실행해도 중복으로 들어가지 않는다.

- `-v ON_ERROR_STOP=1 -1`: 한 문장이라도 실패하면 거기서 멈추고 전부 되돌린다. 이 옵션이 없으면 psql은 오류가 나도 다음 문장을 계속 실행하고 종료 코드도 0이라, 일부만 들어간 채 성공처럼 보인다(예: 엔티티에 NOT NULL 칼럼이 새로 생겨 INSERT가 실패할 때).

### 3. 부하 보내기

k6는 설치하지 않고 도커 이미지로 돌린다. 결과 요약은 `load-test/results/`에 저장된다(커밋하지 않는다).

```powershell
docker run --rm --add-host=host.docker.internal:host-gateway -v "${PWD}/load-test:/scripts" grafana/k6:1.0.0 run --summary-export=/scripts/results/read.json /scripts/read.js
docker run --rm --add-host=host.docker.internal:host-gateway -v "${PWD}/load-test:/scripts" grafana/k6:1.0.0 run --summary-export=/scripts/results/login.json /scripts/login.js
docker run --rm --add-host=host.docker.internal:host-gateway -v "${PWD}/load-test:/scripts" grafana/k6:1.0.0 run --summary-export=/scripts/results/stress.json /scripts/stress.js
```

- 조회는 약 4분 30초, 로그인은 약 2분 30초, 한계 찾기는 약 6분 걸린다.
- 한계 찾기를 돌릴 때는 작업 관리자(성능 탭, 맥은 활동 모니터)로 CPU를 같이 본다. java(백엔드)와 postgres 중 어느 쪽이 먼저 차는지가 병목의 단서다.
- `--add-host`는 컨테이너 안에서 내 PC(`host.docker.internal`)로 접속하게 해 준다. Docker Desktop은 없어도 되지만, WSL에 Docker Engine만 설치한 환경은 이게 없으면 백엔드에 접속하지 못한다.
- 백엔드 주소가 다르면 `-e BASE_URL=http://host.docker.internal:8080`처럼 넘긴다.
- 끝에 `✗`로 표시된 기준(thresholds)이 있으면 그 기준을 넘은 것이다(종료 코드 99).

### 4. 테스트 데이터 지우기

```powershell
docker cp load-test/cleanup.sql trendizm-postgres:/tmp/cleanup.sql
docker exec trendizm-postgres sh -c 'psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" -v ON_ERROR_STOP=1 -1 -f /tmp/cleanup.sql'
```

## 결과 읽는 법

- `http_req_duration` p(95): 요청 100개 중 95개가 이 시간 안에 끝났다. 사용자가 느끼는 속도에 가깝다.
- `http_req_failed`: 실패(4xx·5xx·연결 실패) 비율. 문서 상세의 404(범위 안의 빈 id)는 실패로 세지 않는다.
- `dropped_iterations`: 목표만큼 보내지 못한 요청 수. 0이 아니면 실패율이 0%여도 목표 부하를 다 건 것이 아니다(k6의 maxVUs 부족 또는 서버가 느려 VU가 모자람).
- `{name:keyword-search}`처럼 요청 종류별로 나눠 본다. `keyword-miss`는 결과가 0건인 키워드 검색이다. 종류와 상관없이 모두 느려지면 특정 API가 아니라 DB·커넥션 같은 공통 자원 앞에서 기다리는 것이다.
- 병목을 좁힐 때는 작업 관리자(java와 VmmemWSL) → `docker stats`(postgres와 k6) → `EXPLAIN ANALYZE`(쿼리) 순서로 본다.
- 같은 PC에서 k6·백엔드·DB가 CPU를 나눠 쓰므로 숫자는 절대값보다 **개선 전후 비교**에 쓴다.

## 결과 기록

2026-11-30, 테스트 데이터(seed.sql) 기준. 개발용 PC 한 대에서 k6·백엔드·DB를 함께 돌렸다.
아래 stress 결과는 의견 목록·없는 키워드·`dropped_iterations` 기준을 넣기 **전** 스크립트로 잰 값이다. 다시 재면 이 표를 바꾼다.

| 시나리오 | 부하 | 요청 수 | 중앙값 | p95 | 실패 | 비고 |
|---|---|---|---|---|---|---|
| read | 동시 100명 (초당 약 58건) | 15,121 | 11.5ms | 21.5ms | 0% | CPU 40% 미만, 한계 아님 |
| login | 초당 40건 | 3,225 | 78.8ms | 86.9ms | 0% | 대부분 BCrypt 계산(의도된 비용) |
| stress | 초당 100 → 1,000건 | 143,032 | 48.6ms | 1,590ms | 0% | 초당 약 600건에서 포화, 22,719건 못 보냄 |
| stress `RATE=700` 개선 전 | 초당 700건 | 44,800 | 1,565ms | 1,759ms | 5건 | 실제 처리 약 600건/초, postgres CPU 670% |
| stress `RATE=700` 인덱스 후 | 초당 700건 | 49,478 | 10ms | 73ms | 12건 | 목표대로 700건/초, postgres CPU 약 320% |

실패(5건, 12건)는 모두 응답 코드 없이 k6가 연결을 여는 단계에서 시간이 초과된 것(k6 오류 1211)이다. 서버 오류가 아니라 Docker 네트워크 환경 문제로 본다.

### 병목과 개선 (stress)

- **병목**: PostgreSQL. 최고 부하에서 postgres CPU 670%, 백엔드(java) 약 7%. 네 API의 p95가 모두 1.58~1.60초로 같았다(공통 자원 앞에서 대기).
- **원인**: 밈 최근 목록·키워드 검색이 `created_at` 순으로 정렬하는데 맞는 인덱스가 없어 요청마다 `memes` 전체를 읽고 정렬했다. 목록마다 전체 개수(count)도 매번 셌다.

  | API | 본문 쿼리 | 개수 쿼리 |
  |---|---|---|
  | 최근 목록 | 10.6ms → 0.07ms | 8.4ms (그대로) |
  | 키워드 검색 | 6.3ms → 0.04ms | 5.5ms (그대로) |
  | 단어 찾기 | 0.17ms | 0.12ms |

- **개선**: 로컬 DB에만 인덱스를 추가해 확인했다(코드 반영은 밈 검색 담당이 진행). 코드에는 `(created_at DESC, id DESC)`를 제안했다. `status`를 앞에 둔 인덱스는 경고 상태가 추가돼 조건이 `status IN (...)`이 되면 다시 전체 스캔이 된다.
- **남은 과제**: 개수 쿼리(약 9ms)는 목록 API를 `Slice`로 바꾸면 없앨 수 있다.
