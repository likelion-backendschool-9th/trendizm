<!-- BEGIN:nextjs-agent-rules -->

## This is NOT the Next.js you know

This version has breaking changes — APIs, conventions, and file structure may all differ from your training data. Read the relevant guide in `node_modules/next/dist/docs/` (resolved from this file's directory; in monorepos the `next` package may not be visible from the repo root) before writing any code. Heed deprecation notices.

This block is written and re-added by `next dev` — verify at `node_modules/next/dist/server/lib/generate-agent-files.js`. Removing it from a diff only re-creates the uncommitted change; committing it with your work keeps the tree clean.

<!-- END:nextjs-agent-rules -->

## 백엔드 API 호출

- 클라이언트 컴포넌트에서는 `lib/api/client.ts`의 `apiFetch`, 서버 컴포넌트에서는 `lib/api/server.ts`의 `serverFetch`를 쓴다. `fetch`로 백엔드를 직접 부르지 않는다.
- 주소는 백엔드 경로 그대로 쓴다. 예: `apiFetch<PageResponse<Feed>>("/api/feeds?page=0")`.
- 인증은 BFF 방식이다. 브라우저의 `/api/**` 요청은 Next 서버의 `app/api/[...path]/route.ts`가 받아 백엔드(`BACKEND_URL`, 기본 `http://localhost:8080`)로 전달하고, `access_token` 쿠키를 `Authorization: Bearer` 헤더로 바꿔 붙인다. 로그인·가입·재발급은 `app/api/auth/*/route.ts`가 토큰을 쿠키로 저장하고 회원 정보(`LoginMember`)만 돌려준다. 로그아웃(`/api/auth/logout`)은 리프레시 토큰을 폐기하고 두 쿠키를 지운다. 로그인 여부만 알면 되는 곳은 `lib/api/loginCheck.ts`의 `checkLogin()`을 쓴다(로그인 안 했으면 `null`. 쿠키가 없으면 401·재발급 요청이 생기지 않는다). 로그인하지 않았으면 로그인 화면으로 보내야 하는 곳은 `apiFetch("/api/auth/me")`를 쓴다. 공통 코드는 `lib/api/bff.ts`(서버 전용)에 있다.
- BFF의 쓰기 요청(POST·PUT·PATCH·DELETE)은 요청 출처(Origin)가 우리 사이트가 아니면 403(`CROSS_SITE_REQUEST`)으로 막는다(`lib/api/bff.ts`의 `isCrossSiteWrite`). 새 Route Handler에서 쓰기 요청을 받으면 같은 검사를 넣는다.
- 로그인 토큰은 HttpOnly 쿠키라서 자바스크립트로 읽거나 저장하지 않는다. `apiFetch`가 401을 받으면 토큰을 한 번 재발급하고 다시 요청하며, 그래도 401이면 `/login?next=...`로 보낸다. 재발급이 네트워크 오류나 5xx로 실패하면 로그인이 풀렸는지 알 수 없으므로, 로그인 화면으로 보내지 않고 `ApiError`(`REISSUE_UNAVAILABLE`)를 던진다. 화면을 그리기 전에 재발급하는 `app/api/auth/session/route.ts`는 이때 `/login-check?next=...`로 보내고, 그 화면이 다시 확인해 원래 화면이나 로그인 화면으로 보낸다.
- 실패하면 `ApiError`(`status`, `code`, `message`, `errors`)를 던진다. 입력칸 오류는 `error.fieldMessage("email")`로 꺼낸다. 서버에 닿지 못한 경우도 `ApiError`(`code` `NETWORK_ERROR`)다. Next 서버에 못 닿으면 `status` 0, Next 서버가 백엔드에 못 닿으면 `status` 502다.
- `cacheComponents`가 켜져 있어서 서버 컴포넌트에서 `serverFetch`를 그냥 부르면 빌드가 실패한다. 공개 데이터든 로그인이 필요한 데이터(`withAuth: true`)든 지금은 그 컴포넌트를 `<Suspense>`로 감싼다.
- `"use cache"`는 쓰지 않는다. 붙인 데이터는 빌드할 때 미리 만들어져서 빌드 중에 백엔드를 부르는데, CI·배포 빌드에는 백엔드가 없어 빌드가 실패한다. 빌드 환경에서 백엔드에 접근할 수 있게 되면 그때 다시 정한다.
- 로그인 후 돌아갈 주소(`/login?next=...`)는 `lib/safeRedirect.ts`의 `sameOriginUrl`로 같은 사이트 주소인지 확인해서 쓴다. 다른 사이트로 보내는 열린 리다이렉트를 막기 위해서다. 문자열 규칙(`//`로 시작하면 막기 등)으로 직접 검사하지 않는다. 탭·줄바꿈, `/.//` 같은 경로로 우회된다.
- 목록 API의 `page`는 0부터, 화면의 페이지 번호는 1부터다. `toApiPage`, `toUiPage`로 바꾼다.
- 응답·에러 형식과 에러 코드는 노션 WBS 1.7 "API 명세 작성" 페이지를 따른다.

## 화면 스타일

- 화면을 만들거나 고칠 때는 [STYLEGUIDE.md](STYLEGUIDE.md)를 따른다. 아래는 자주 틀리는 것만 추린 요약이다.
- 화면에 따라 쓰는 토큰과 공용 클래스가 다르다. 고치는 화면이 어느 묶음을 쓰는지 먼저 확인하고 그 묶음만 쓴다. 한 화면에 두 묶음을 섞지 않는다.

  | 모양 | 화면 | 토큰 (`styles/tokens.css`) | 공용 클래스 |
  | --- | --- | --- | --- |
  | 회색 톤, 각진 모서리 | 헤더, 푸터, `/lookup`, `/ranking`, `/feed`, `/mypage`, `/admin`, `/signup/further`, `/login-check`, `/forgot-password`, `/withdrawn`, 404 | 앞머리 없음 (`--color-*`, `--gray-*`, `--accent-*`) | `styles/components.css` (`.btn`, `.chip`, `.card` 등) |
  | 보라 강조, 둥근 모서리 | 사이드바, `/`, `/rating`, `/item`, `/login`, `/signup`(추가정보 제외), `/intro`, 신고 모달 | `--b-*` | `styles/components-b.css` (`.b-btn`, `.b-chip`, `.b-tag` 등) |
  | 보라색 면, 큰 둥근 모서리 | `/mypage/points` | `--c-*` | 없음(그 화면의 CSS Module) |

- 색·글자·간격 값은 `styles/tokens.css`의 토큰으로 쓰고, 그 화면만의 배치는 컴포넌트 옆의 `*.module.css`에 쓴다. 인라인 `style`은 데이터로 계산한 값(막대 폭 등)에만 쓴다.
- 아이콘은 `components/Icon.tsx`, 로고는 `components/Logo.tsx`를 쓴다. 이모지를 아이콘으로 쓰지 않는다.
- 모달은 `styles/components.css`를 쓰는 화면이면 `components/Modal.tsx`, `styles/components-b.css`를 쓰는 화면이면 `components/BModal.tsx`를 쓴다. 신고는 어느 화면에서나 `components/ReportButton.tsx`를 쓴다.
- 페이지 번호는 `components/Pagination.tsx`를 쓰고 `styles/components-b.css`를 쓰는 화면에서는 `variant="b"`를 넘긴다.
- 틀: 헤더(`app/_components/SiteHeader.tsx`)는 화면 폭을 다 쓰고, 1024px 이상에서 그 아래 왼쪽에 사이드바(`SiteSidebar.tsx`)가 붙는다. 관리자와 로그인·로그인 확인·회원가입·비밀번호 찾기·탈퇴 완료 화면에는 사이드바가 없다. 헤더·사이드바의 크기와 여백은 서로 맞춰 정한 값이라 바꿀 때 두 CSS 파일(`SiteHeader.module.css`, `SiteSidebar.module.css`)의 머리말을 먼저 읽는다.
- 글꼴은 Pretendard(npm 패키지) 하나다. 외부 CDN 글꼴이나 다른 웹폰트 파일을 넣지 않는다.

## 정적 파일

- `public/images`, `public/files`는 로컬 업로드 전용(gitignore)이다. 커밋할 정적 파일은 `public/assets`에 둔다. 자세한 내용은 루트 `AGENTS.md`의 "업로드 파일"을 따른다.
