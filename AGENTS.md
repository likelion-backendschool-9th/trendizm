# AGENTS.md

trendizm: 검색해도 안 나오는 밈, 그 출처와 의미를 함께 찾는 서비스.

## 문서 우선순위

- 이 파일(루트 `AGENTS.md`)이 기준이다.
- `frontend/AGENTS.md`, `backend/AGENTS.md`는 그 디렉터리에만 필요한 추가 내용이 있을 때만 둔다. 해당 디렉터리에서 작업할 때 참고용으로 함께 읽고, 이 파일과 충돌하면 이 파일을 따른다.
- `frontend/AGENTS.md`의 `nextjs-agent-rules` 블록은 `next dev`가 자동으로 다시 쓰므로 수정하지 않는다. 프론트엔드 전용 내용은 블록 바깥에 적는다.

## 구성

| 디렉터리 | 스택 |
| --- | --- |
| `backend/` | Spring Boot 4.1.2, Java 21, Gradle, JPA(PostgreSQL), Redis, Spring Security |
| `frontend/` | Next.js 16.4.6, React 19.3, TypeScript |

Spring Boot 4와 Next.js 16은 이전 버전과 API가 다르다. 이전 버전 사용법을 가정하지 말고 공식 문서나 의존성 소스로 확인한다.

## 명령어

| 위치 | 명령 | 용도 |
| --- | --- | --- |
| `backend/` | `./gradlew build` | 빌드(테스트 포함) |
| `backend/` | `./gradlew test` | 테스트 |
| `frontend/` | `npm run dev` | 개발 서버 |
| `frontend/` | `npm run build` | 빌드 |
| `frontend/` | `npm run lint` | 린트 |

- 백엔드 테스트는 H2로 실행되어 로컬 PostgreSQL 없이 돌아간다. 설정과 규칙은 [테스트](#테스트) 섹션을 따른다.
- `application.yml`은 gitignore 대상이다. 커밋하지 않고, 비밀번호 같은 값을 출력하거나 다른 파일로 옮기지 않는다.
- 프론트엔드에는 테스트 스크립트가 없다.

## 백엔드 구조 (헥사고날)

도메인 패키지(`accuse`, `activity`, `admin`, `aianalysis`, `auth`, `chat`, `embedding`, `feed`, `item`, `lookup`, `member`, `mypage`, `notification`, `point`, `ranking`, `rating`, `save`)마다 같은 구조를 따른다. `feed`를 예로 들면:

```
com.trendizm.backend.feed
├── domain
│   ├── entity/Feed.java                        엔티티
│   └── enums/FeedStatus.java                   enum (상태·종류 등 정해진 값)
├── application
│   ├── port/FeedService.java                   유스케이스 인터페이스 (in 포트)
│   ├── port/in/FeedServiceImpl.java            유스케이스 구현
│   ├── port/in/lib/                            ServiceImpl만 쓰는 보조 규칙 (필요할 때만)
│   ├── port/out/FeedRepository.java            저장소 인터페이스 (out 포트)
│   ├── port/out/external/                      엔티티 저장소가 아닌 out 포트·조회 결과 타입 (필요할 때만)
│   ├── exception/FeedErrorCode.java            도메인 에러 코드
│   ├── dto/FeedsResponse.java                  응답 DTO (이름은 엔드포인트 URL 기준)
│   ├── dto/command/                            서비스에 넘기는 입력값 Command·Query (필요할 때만)
│   └── event/                                  도메인 이벤트 (필요할 때만)
└── adapter
    ├── in/web/FeedController.java              REST 컨트롤러
    ├── in/web/dto/FeedRequest.java             요청 DTO
    └── out/persistence/JpaFeedRepository.java  out 포트 구현 (Spring Data)
```

- 이 구조는 "최소 변경" 같은 다른 규칙보다 우선한다. 비어 있거나 구현체가 하나뿐인 포트 인터페이스도 불필요한 추상화로 보고 생략하지 않는다.
- 컨트롤러는 `XxxService` 인터페이스에만, 서비스는 `port/out/XxxRepository`에만 의존한다. `XxxServiceImpl`과 `JpaXxxRepository`를 직접 참조하지 않는다.
- `JpaXxxRepository`는 `JpaRepository`와 out 포트를 함께 상속하는 인터페이스다. 새 조회는 out 포트에 Spring Data 메서드 이름(`findByXxx`)으로 추가한다.
- 요청 DTO는 `adapter/in/web/dto`, 응답 DTO는 `application/dto`에 record로 둔다. `application/dto` 바로 아래 파일은 `XxxResponse`만 둔다(`ArchitectureTest`).
  - 웹 요청 DTO(`adapter/in/web/dto`)의 이름은 URL 규칙을 따르지 않는다. 예: `SignupRequest`
- 컨트롤러가 돌려주는 응답의 이름은 엔드포인트 URL로 짓는다. `/api`와 경로 변수(`{xxxId}`)를 빼고, 경로 변수 바로 앞 조각은 단수로 바꾸고, 조각마다 첫 글자를 대문자로 이어 붙인 뒤 `Response`를 붙인다. HTTP 메서드(Get·Put·Delete 등)는 이름에 넣지 않는다.
  - 예: `GET /api/feeds` → `FeedsResponse`, `GET /api/items/{itemId}` → `ItemResponse`, `PUT /api/admin/feeds/{feedId}/visibility` → `AdminFeedVisibilityResponse`, `GET /api/activity/popular-searches` → `ActivityPopularSearchesResponse`
  - 한 URL의 여러 메서드가 같은 모양을 돌려주면 응답 하나를 같이 쓴다. 예: `GET`·`PATCH /api/members/me` → `MembersMeResponse`
  - 한 URL에서 메서드마다 모양이 다르면, 주 동작(보통 `GET`)은 URL 이름의 record를 쓰고 나머지는 그 파일 안의 중첩 record로 둔다. 예: `GET /api/items` → `ItemsResponse`, `POST /api/items` → `ItemsResponse.Create`
  - 여러 URL이 같은 값을 돌려줘도 URL마다 응답 파일을 따로 둔다. 서비스는 공통 메서드로 만든 값을 URL 응답의 정적 메서드 `of(...)`로 옮기거나, 변환 함수를 받는 공통 메서드로 만든다. 예: `PATCH /api/admin/memes/{memeId}` → `AdminMemeResponse`, `DELETE /api/admin/memes/{memeId}/thumbnail` → `AdminMemeThumbnailResponse`
    - 같은 도메인 `application/dto`의 record 하나를 받는 `of(X)`는 X를 옮기는 사본으로 보고, 필드 이름·타입·순서를 X와 똑같이 둔다(`ArchitectureTest`). X에 필드를 추가하면 사본에도 추가한다. 다른 도메인의 값을 일부만 담거나 바꿔 담는 `of`는 해당하지 않는다. 예: `ItemsResponse.Create.of(ItemResponse)`는 사본, `AdminMemeResponse.AiFlag.of(AiAnalysisResponse)`는 사본이 아니다
  - 관리자 URL(`/api/admin/**`)의 응답도 그 응답을 만드는 도메인에 둔다. 예: feed의 `GET /api/admin/feeds/clusters` → `feed/application/dto/AdminFeedsClustersResponse`
  - 엔드포인트가 직접 돌려주지 않고 다른 응답 안에만 들어가는 값과, in 포트가 다른 도메인에 돌려주는 값은 URL이 없으므로 내용에 맞는 `XxxResponse`로 짓고 파일을 따로 둔다. 예: `FeedResponse`(`FeedsResponse` 안의 한 줄), `MemberContactResponse`
- 같은 도메인 엔티티를 참조하는 응답은 `XxxResponse.from(entity)`로 만든다. 응답 안에 넣은 중첩 record(예: `ItemsResponse.Create`)도 같다.
  - 엔티티를 참조하지 않는 묶음 응답(다른 응답과 값을 묶은 응답, 처리 결과 개수 등. 예: `RankingsResponse`)과 엔티티가 없는 도메인(예: `auth`)의 응답은 `from` 없이 생성자로 만든다.
  - 엔티티 하나로 만들 수 없는 응답(엔티티 여러 개를 합치거나 다른 값이 더 필요한 응답)은 엔티티를 참조하지 않는 record로 두고, 변환은 `XxxServiceImpl`이나 `port/in/lib`에서 한다. 예: `AdminMemberSanctionsResponse`는 `member/application/port/in/lib/SanctionHistoryRules`가 만든다.
- 서비스에 넘기는 입력값(`XxxCommand`, `XxxQuery` 등)은 `application/dto/command`에, 도메인 이벤트(`XxxEvent`)는 `application/event`에 둔다. `application/dto`의 하위 패키지는 `command` 하나뿐이다(`ArchitectureTest`).
  - 다른 도메인은 `application/dto`, `application/dto/command`, `application/event` 바로 아래 타입만 import할 수 있다(`ArchitectureTest`). 예: notification이 받는 이벤트, item·lookup·rating이 accuse에 넘기는 `CreateAccuseCommand`
- 엔티티는 `protected` 기본 생성자와 정적 팩토리 `create(...)`로 만들고, 수정은 엔티티 메서드를 호출해 변경 감지로 저장한다.
- 엔티티는 `domain/entity`, enum은 `domain/enums`에 둔다.
- `port/out` 바로 아래에는 엔티티 저장소(테이블 하나를 다루고 `JpaXxxRepository`가 상속하는 `XxxRepository`)만 둔다. 그 밖의 out 포트(외부 웹 접속, 파일 저장, Redis, 토큰, 실시간 전송 등)와, 저장소 조회가 돌려주는 엔티티가 아닌 타입(예: 집계 record `CountByKey`, 프로젝션 `ItemPreviewRow`)은 `port/out/external`에 둔다.
- ServiceImpl만 쓰는 보조 규칙(DB를 쓰지 않는 검사·계산 등)은 `port/in/lib`에 둔다. 이 패키지도 `port/in` 아래라서 컨트롤러·어댑터는 참조할 수 없다(`ArchitectureTest`).
- 값이 정해진 칼럼(상태·종류 등)은 DB enum 타입을 쓰지 않는다. ERD와 DB는 `varchar(30)`, 엔티티는 `@Enumerated(EnumType.STRING)`과 `@Column(length = 30)`으로 둔다. 허용 값은 Java enum이 기준이고, ERD 칼럼 note에는 enum 위치만 적는다.
  - 이유: PostgreSQL enum 타입 칼럼에는 `@Enumerated(STRING)`이 보내는 문자열이 들어가지 않아 저장할 때 오류가 난다(42804). 로컬(`ddl-auto: update`)과 테스트(H2)에서는 드러나지 않는다.
  - 화면에 한글 이름이 필요하면 enum에 `label` 필드로 둔다. 예: `CHARGE("충전")`
- 서비스 클래스에는 `@Transactional(readOnly = true)`를 붙이고, 쓰기 메서드에만 `@Transactional`을 붙인다.
- 다른 도메인은 in 포트(`application/port/XxxService` 인터페이스)로만 호출한다.
- 다른 도메인의 엔티티(`domain`), 리포지토리(`port/out`, `JpaXxxRepository`), `XxxServiceImpl`은 직접 참조하지 않는다.
- in 포트 메서드는 엔티티 대신 DTO(`application/dto`)를 주고받는다. 다른 도메인의 DTO는 import해도 된다.
- 다른 도메인 호출은 `XxxServiceImpl`에서만 한다. 컨트롤러·어댑터에서는 호출하지 않는다.
- 도메인끼리 서로 호출하는 순환 구조(A → B, B → A)는 만들지 않는다.
- 로그인 없이 허용할 경로는 `auth/adapter/out/security/SecurityConfig`의 `permitAll` 목록에 추가한다. 공개 경로는 조회(`HttpMethod.GET`)만 허용하고, 쓰기 요청은 로그인을 요구한다. 새 컨트롤러를 만들면 공개 여부를 정해 `SecurityConfigTest`의 `ACCESS`에도 추가한다.
  - 예외는 포트원 결제 웹훅 `POST /api/points/webhook` 하나다. 포트원 서버가 로그인 없이 부르므로 서명 확인(`point/adapter/out/pg/PortOnePaymentGateway`)이 유일한 인증이다. 서명이 틀리거나 시각이 오래된 요청은 거절하고, 본문의 금액·상태는 믿지 않고 포트원에 다시 조회한다. 쓰기 공개 경로를 더 만들지 않는다.
- 컨트롤러에서 로그인 사용자가 필요하면 `@AuthenticationPrincipal(expression = "id") Long userId`로 id만 받는다. `CustomUserDetails`는 auth의 Spring Security 어댑터 구현이므로 다른 도메인에서 참조하지 않는다.
- 인증은 BFF 방식이다. 브라우저는 Next 서버(`frontend/app/api`)만 부르고, Next 서버가 쿠키의 토큰을 `Authorization: Bearer` 헤더로 바꿔 백엔드에 보낸다. 백엔드는 쿠키를 읽거나 내려 주지 않고, 로그인·가입·재발급 응답 본문으로 토큰을 준다.
- `TODO(<도메인>)` 주석에 구현 순서가 적혀 있으면 그 순서를 따른다.
- 위 규칙 중 변경 감지로 저장, `findByXxx` 메서드 이름, `TODO` 순서, `port/out/external`·`port/in/lib`·`dto/command`·`event`에 둘 파일, 응답 이름을 URL에 맞추는 것, 변환 위치(`of`·`port/in/lib`)를 뺀 나머지는 테스트로 검사한다. 규칙을 어기면 `./gradlew test`가 실패한다.
  - 구조·의존 규칙: `src/test/.../ArchitectureTest` (ArchUnit)
  - 공개 경로 규칙: `src/test/.../auth/adapter/out/security/SecurityConfigTest`

## 공통 패키지 (global)

`com.trendizm.backend.global`은 도메인이 아닌 공통 패키지다(`error`: 예외·에러 응답, `response`: 공통 응답, `validation`: 요청 글 검증 정규식 `TextPattern`, `web`: 외부 주소 접속 `SafeHttpClient`, 대표 이미지 메타 태그(og:image 등) 읽기 `MetaImageParser`, 이미지 형식 확인 `ImageType`, 사용자 IP(`X-Real-IP`) 읽기 `ClientIp`).

- `global`의 하위 패키지(`global.error`, `global.response` 등)는 모든 도메인에서 import할 수 있다. `global` 패키지 바로 아래 클래스는 import하지 않는다.
- 반대로 `global`은 도메인 패키지를 참조하지 않는다.
- 사용자가 넣었거나 외부에서 받아 온 주소(밈 출처, 수집한 게시물·이미지 주소 등)에 서버가 접속할 때는 `global.web.SafeHttpClient`를 쓴다. `HttpClient`·`RestClient` 등으로 직접 접속하지 않는다.
  - 이유: 내부망 주소 차단(SSRF 방지), 리다이렉트할 때마다 같은 규칙으로 다시 검사, 시간·크기 제한을 한 곳에서 지키기 위해서다. 따로 만들면 한쪽만 고쳐 보안 구멍이 남을 수 있다.
  - 우리가 정한 고정 주소의 외부 API(예: Gemini)는 해당하지 않는다.
  - 받은 파일을 우리 주소(`/images/**`)로 내보낼 이미지로 저장할 때는 `global.web.ImageType`으로 형식(Content-Type과 파일 앞부분)을 확인한다.
- 서비스에서 예상한 실패(대상 없음, 중복, 권한 없음 등)는 `throw new BusinessException(XxxErrorCode.상수)`로 알린다. `GlobalExceptionHandler`가 `{ code, message }` 응답으로 바꾼다.
- 에러 코드는 도메인마다 `application/exception/XxxErrorCode` enum으로 만들고 `ErrorCode`를 구현한다. 특정 도메인에 속하지 않는 실패는 `CommonErrorCode`를 쓴다.
  - `code()`는 상수 이름을 그대로 쓰므로, `CommonErrorCode`나 다른 도메인과 겹치지 않게 짓는다. 예: `MEMBER_NOT_FOUND`
  - 다른 도메인의 `XxxErrorCode`는 참조하지 않는다. 그 도메인의 실패는 그 도메인 서비스가 던진다.
- 요청에서 받는 글(제목·내용·댓글·검색어 등)은 `global.validation.TextPattern`으로 검사한다. 요청 DTO에 `@Pattern(regexp = TextPattern.NO_CONTROL)`을 붙인다. PostgreSQL은 NULL 문자를 저장하지 못해 500이 나고, H2 테스트에서는 드러나지 않는다. 여러 도메인이 부르는 서비스(예: 신고)는 서비스에서도 검사한다.
- `global.error.ErrorResponse`는 스프링의 `org.springframework.web.ErrorResponse`와 이름이 같다. import할 때 패키지를 확인한다.
- 목록 응답은 Spring `Page`를 그대로 내보내지 않고 `PageResponse`로 감싼다. 엔티티를 DTO로 바꾸는 일은 `XxxServiceImpl`에서 한다. 예: `PageResponse.from(feedPage, FeedResponse::from)`
- `global` 의존 방향과 다른 도메인 `XxxErrorCode` 참조 금지는 `ArchitectureTest`로 검사한다. 나머지 규칙은 테스트로 검사하지 않는다.

## 테스트

- 테스트는 H2(PostgreSQL 호환 모드)로 실행해서 Docker Compose 환경이 아닌 로컬 환경에서도 `./gradlew test`를 통해 테스트를 실행할 수 있다.
- 설정 파일: `backend/src/test/resources/application.properties` (테스트 전용이고 비밀번호 같은 민감정보 없음)
- 테스트 이름 규칙: 메서드명은 한글 허용, `@DisplayName` 사용
- 저장소 테스트는 `@SpringBootTest` + `@Transactional`로 테스트. 테스트가 끝나면 롤백.
- 테스트 데이터는 각 테스트 클래스의 `@BeforeEach`에서 엔티티를 직접 저장해 만든다. 공용 SQL 파일(`test.sql`)은 쓰지 않는다.

## 초기 데이터

| 파일 | 용도 |
| --- | --- |
| `backend/src/main/resources/data.example.sql` | 로컬에서 화면을 확인할 때 쓰는 초기 데이터 예시. 커밋한다 |
| `backend/src/main/resources/data.sql` | 위 파일을 복사해 각자 쓰는 파일. 커밋하지 않는다(`.gitignore`) |

- 테스트는 `data.sql`의 데이터에 기대지 않는다. 테스트에 필요한 데이터는 그 테스트 클래스 안에서 만든다.
- 테스트에서는 `data.sql`이 실행되지 않게 한다. H2는 내장 DB라서 기본 설정이면 `src/main/resources/data.sql`도 실행되므로, 테스트 설정에 `spring.sql.init.mode=never`를 둔다.
- 공용 `test.sql`을 쓰지 않는 이유:
  - 여러 사람이 한 파일을 같이 고치면 develop에 합칠 때 충돌이 잦고, 쓰지 않는 더미 데이터가 계속 쌓인다.
  - 테스트에 필요한 데이터를 직접 만들면, 테스트 코드만 봐도 어떤 데이터로 무엇을 검사하는지 바로 보인다.
  - 테스트가 서로 영향을 주지 않아서, 순서나 다른 사람의 작업과 상관없이 항상 같은 결과가 나온다.

## 업로드 파일

사용자가 올린 이미지와 파일은 저장소와 컨테이너 밖의 폴더에 저장한다. 다시 배포해도 파일이 남게 하기 위해서다.

| 환경 | 저장 폴더 (`trendizm.upload.image.dir`, `trendizm.upload.file.dir`) | 내보내는 곳 | 주소 |
| --- | --- | --- | --- |
| 운영 | 컨테이너 `/data/images`, `/data/files` (서버 `/home/trendizm/images`, `/home/trendizm/files`를 `compose.prod.yaml` `volumes`로 연결) | compose의 `proxy`(nginx, `nginx/proxy.conf`) | `/images/**`, `/files/**` |
| 로컬 | `frontend/public/images`, `frontend/public/files` (gitignore) | `next dev` | `/images/**`, `/files/**` |
| 테스트 | `build/test-upload-images`, `build/test-upload-files` | 없음 | - |

- 백엔드는 폴더를 `@Value("${trendizm.upload.image.dir:../frontend/public/images}")`, `@Value("${trendizm.upload.file.dir:../frontend/public/files}")`로 읽는다. 기본값은 로컬 경로로 두고 운영은 환경 변수로 바꾼다.
  - 이유: 기본값이 로컬 경로면 팀원마다 로컬 설정을 추가하지 않아도 되고, 챙길 곳은 `compose.prod.yaml` 한 곳이다.
- 운영은 `compose.prod.yaml` backend의 `environment`에 `TRENDIZM_UPLOAD_IMAGE_DIR: /data/images`, `TRENDIZM_UPLOAD_FILE_DIR: /data/files`를 둔다.
  - 빠뜨리면 기본값 경로(컨테이너 안 `/frontend/public/images`)를 가리킨다. 그 상위 폴더가 없어서 시작할 때 실패한다(아래 상위 폴더 확인). backend는 `read_only: true`라 볼륨으로 연결한 폴더에만 쓸 수 있다.
- 로컬 기본값의 상대 경로는 실행 위치(`backend/`) 기준이다. IDE에서 저장소 루트를 작업 폴더로 실행하면 저장소 밖을 가리키므로, IDE 실행 설정의 작업 폴더를 `backend/`로 두거나 각자 `application.yml` 또는 `application-local.yml`(둘 다 gitignore)에 절대 경로를 적는다.
- 저장 코드는 시작할 때 저장 폴더의 상위 폴더가 있는지 확인하고, 없으면 실패한다. 실행 위치가 다르거나 운영에서 환경 변수를 빠뜨렸을 때 첫 업로드가 아니라 시작할 때 드러나게 하기 위해서다. 예: `lookup`의 `LocalThumbnailStorage`
- 로컬 업로드 파일은 `npm run dev`(`next dev`)로 실행할 때만 바로 보인다. `npm run start`(`next start`)는 시작할 때 `public` 폴더의 파일 목록을 한 번만 읽어서, 서버를 켠 뒤 들어온 파일은 서버를 다시 켜야 보인다.
- 테스트는 `src/test/resources/application.properties`에 `build/` 아래 폴더를 적는다. 적지 않으면 테스트 파일이 로컬 기본값인 `frontend/public` 아래에 쌓인다.
- `images` 아래 하위 폴더는 새 업로드 폴더로 보지 않는다. 설정 키·환경 변수·볼륨을 따로 두지 않고 `trendizm.upload.image.dir` 아래에 만든다. 예: 밈 문서 썸네일과 순위 링크 썸네일은 `thumbs`(주소 `/images/thumbs/**`)
- 업로드 폴더를 새로 추가하면 아래를 함께 바꾼다.
  - `compose.prod.yaml` backend의 `volumes`에 서버 폴더 연결. backend는 `read_only: true`라서 연결하지 않은 폴더에는 쓰지 못한다
  - `compose.prod.yaml` backend의 `environment`에 컨테이너 안 경로(`TRENDIZM_UPLOAD_<이름>_DIR`)
  - 서버 폴더에 컨테이너 사용자(uid 100)의 쓰기 권한: `setfacl -m u:100:rwx,d:u:100:rwx <폴더>`
  - `nginx/proxy.conf`에 `location` 추가, `compose.prod.yaml` proxy의 `volumes`에 서버 폴더를 읽기 전용(`:ro`)으로 연결. 서버 nginx(`/etc/nginx/sites-available/trendizm`)는 모든 경로를 proxy로 넘기기만 하고, 경로 나누기는 배포로 함께 바뀌는 `proxy.conf`가 맡는다
  - 로컬 폴더를 루트 `.gitignore`와 `frontend/.dockerignore`에 추가
- 백엔드 컨테이너 사용자의 uid는 100으로 고정한다(`backend/Dockerfile`의 `adduser -u 100`). 서버 폴더의 ACL이 이 번호를 기준으로 한다.
- 이 섹션의 규칙은 테스트로 검사하지 않는다.

## 의존성

npm·pnpm 패키지와 Gradle 의존성도 공급망 공격 대상이다. 정상 패키지의 새 버전이나, 그 패키지가 실행 중에 받아오는 파일이 변조될 수 있다.

### 추가·업그레이드 전

- 의존성을 추가하거나 버전을 바꾸기 전에 사용자에게 묻는다. 패키지 이름, 정확한 버전, 공개일, 필요한 이유를 함께 알린다.
- 공개된 지 7일이 지난 버전만 쓴다.
  - npm: `frontend/.npmrc`의 `min-release-age=7`이 강제한다. 급한 보안 패치라 예외가 필요하면 사용자 승인을 받고 그 명령에만 `--min-release-age=0`을 붙인다.
  - Gradle: 강제하는 설정이 없다. Maven Central에서 공개일을 직접 확인한다.
  - pnpm으로 바꾸면 `pnpm-workspace.yaml`에 `minimumReleaseAge: 10080`(분 단위, 7일)을 넣는다.
- 정확한 버전으로 고정한다.
  - npm: `npm install --save-exact <패키지>@<버전>`
  - Gradle: `+`, `latest.release`, `-SNAPSHOT` 같은 동적 버전을 쓰지 않는다. Spring Boot가 관리하는 의존성은 버전을 적지 않고 Spring Boot 버전을 따른다.
- npm 패키지는 설치 스크립트를 확인한다: `npm view <패키지>@<버전> scripts.preinstall scripts.install scripts.postinstall`. 있으면 내용을 보여 주고 설치할지 묻는다.

### 추가·업그레이드 후

- lockfile을 함께 커밋한다: `frontend/package-lock.json`, `backend/gradle.lockfile`.
  - Gradle 의존성을 바꾸면 `backend/`에서 `./gradlew dependencies --write-locks`로 lockfile을 다시 만든다. 다시 만들지 않으면 빌드가 실패한다.
- `package-lock.json`에 새로 들어온 항목(하위 의존성 포함) 중 `"hasInstallScript": true`가 있으면 사용자에게 알린다.
- 아래 검사를 돌린다. 추가하거나 바꾼 의존성 때문에 새로 생긴 문제가 있으면 그 의존성을 쓰지 말고 결과를 보고한다. 원래 있던 문제는 따로 알린다.
  - `osv-scanner scan --lockfile frontend/package-lock.json`, `osv-scanner scan --lockfile backend/gradle.lockfile`: OSV 데이터베이스의 알려진 취약점과 악성 패키지
  - `frontend/`에서 `npm audit signatures`: npm 레지스트리 서명 확인
- OSV-Scanner가 없으면 사용자에게 설치할지 묻는다. [공식 릴리스](https://github.com/google/osv-scanner/releases)에서 공개된 지 7일이 지난 버전을 받고, 같은 릴리스의 `osv-scanner_SHA256SUMS`로 체크섬을 확인한다.

### 외부 CDN

- 프론트엔드에서 외부 CDN의 스크립트나 스타일시트를 불러오지 않는다. 패키지로 설치하거나 직접 호스팅한다.
- 꼭 필요하면 사용자 승인을 받고, `integrity`(SRI 해시)와 `crossorigin` 속성을 붙여 받은 파일이 바뀌면 브라우저가 실행하지 않게 한다.
- 예외: 포트원 결제창(`@portone/browser-sdk`)은 결제할 때 `https://cdn.portone.io/v2/browser-sdk.js`를 불러온다. SDK가 스크립트를 직접 넣어 `integrity`를 붙일 수 없고, 포트원이 파일을 바꾸면 해시가 맞지 않아 결제가 깨지므로 SRI 없이 쓴다. 결제 화면(`/mypage/points`)에서 결제 버튼을 누를 때만 불러온다. 다른 외부 스크립트는 이 예외에 해당하지 않는다.

## 운영 배포

- 운영 서버는 OpenJDK `21.0.13.1+4` 이상으로 실행한다. 그보다 낮은 버전은 [Java4Shell(CVE-2026-114938)](https://securitylabs.datadoghq.com/articles/java4shell-remote-code-execution-in-openjdk-cve-2026-114938/)에 해당한다. AVX-512 VBMI를 지원하는 x86-64 CPU에서 JDK의 Base64 디코더가 잘못된 입력을 받으면 메모리를 덮어쓴다.
  - 컨테이너 이미지에 들어 있는 JDK도 포함한다. Dockerfile 같은 배포 설정을 추가하거나 바꿀 때 베이스 이미지의 JDK 버전을 확인한다.
  - 버전은 셸의 `java -version`이 아니라 실행 중인 프로세스에서 `jcmd <PID> VM.version`으로 확인한다.
- 바로 올릴 수 없으면 JVM 옵션 `-XX:-UseBASE64Intrinsics`를 붙인다. `jcmd <PID> VM.flags -all`에 `UseBASE64Intrinsics = false`가 나오면 적용된 것이다.
- 코드 규칙([협업 규칙](#java4shellcve-2026-114938-대응))만으로는 막을 수 없다. Spring Boot 기본 설정으로 켜져 있는 multipart 요청 파싱이 로그인 없이 열린 경로에서도 각 파트의 필드 이름과 파일명을 JDK 디코더로 디코딩하기 때문이다.

## 협업 규칙

브랜치, 커밋, PR, 이슈 규칙은 [CONTRIBUTING.md](CONTRIBUTING.md)를 따른다. 자주 틀리는 것만 요약하면 다음과 같다.

- 작업 브랜치는 `develop`에서 `<type>/<이슈번호>-<짧은-설명>` 형식으로 만든다. `main`과 `develop`에는 직접 push하지 않는다.
- `hotfix/`를 제외한 모든 작업은 이슈가 있어야 시작한다. 관련 이슈가 없으면 작업 전에 사용자에게 이슈를 만들어 달라고 요청한다.
- `hotfix/`(`main`에서 분기)는 이슈 생성을 권장만 한다. 이슈 없이 브랜치를 만들고 PR을 올릴 수 있다.
- 커밋과 PR 제목은 `<type>: <subject>` 형식이다. subject는 한국어로, 60자 이내, 마침표 없이 쓴다.
- PR 본문은 `.github/PULL_REQUEST_TEMPLATE.md` 양식을 따른다.
- CI(`.github/workflows/ci.yml`)가 작업 브랜치 push와 develop·main으로 가는 PR마다 백엔드 테스트(`backend`), 프론트 lint·운영 빌드(`frontend`)를 돌린다. PR 검사가 통과해야 머지할 수 있다. PR을 올리기 전에 로컬에서 `./gradlew test`, `npm run lint`, `npm run build`로 미리 확인할 수 있다. lint는 오류만 실패로 치고 경고는 허용한다.

### Java4Shell(CVE-2026-114938) 대응

[운영 배포](#운영-배포)의 JDK 기준과 함께 지킨다.

- 로컬 JDK도 `21.0.13.1+4` 이상을 쓴다. 백엔드 작업 전에 `java -version`이 이보다 낮으면 사용자에게 알린다.
- 요청 값(헤더, 쿠키, 쿼리, 본문)을 JDK Base64 디코더(`Base64.getDecoder()`, `Base64.getUrlDecoder()`)로 디코딩하는 코드를 만들지 않는다.
  - 직접 호출하지 않는다. JWT는 jjwt API로 다룬다. jjwt는 JDK 디코더 대신 자체 디코더를 쓴다.
  - Spring Security의 `httpBasic`, `rememberMe`, CSRF(기본 `XorCsrfTokenRequestAttributeHandler`)는 요청 값을 JDK 디코더로 디코딩한다. 이 기능을 켜야 하면 먼저 사용자에게 알린다.
- 로컬과 운영의 JDK가 모두 기준 버전 이상이 되면 이 항목을 지운다.

## 스킬

- 레포에 커밋하는 스킬은 `.agents/skills/skillspector` 하나뿐이다. 다른 스킬은 각자 로컬에만 두고 커밋하지 않는다(`.gitignore`로 제외되어 있다).
- 외부 스킬과 플러그인은 설치 전에 반드시 [`.agents/skills/skillspector`](.agents/skills/skillspector/SKILL.md) 스킬로 검사한다. 검사 규칙, 제공자 설정, 외부 전송 조건은 그 파일을 따른다.
