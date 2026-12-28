# trendizm 스타일 가이드

`frontend`의 화면을 만들거나 고칠 때 따르는 기준이다. 색·글자·간격 값과 공용 클래스, 화면을 짜는 방법을 적는다.

- 값의 기준은 코드다: [styles/tokens.css](styles/tokens.css)(토큰), [styles/components.css](styles/components.css)·[styles/components-b.css](styles/components-b.css)(공용 클래스). 이 문서와 다르면 코드를 따르고 문서를 고친다.
- 화면 구성의 기준은 Figma 와이어프레임이다. 이 문서는 "어떻게 보이게 할지"만 정한다.

| 목차 | |
| --- | --- |
| 1~2 | 두 가지 모양, 파일 구성 |
| 3~5 | 틀(헤더·사이드바·본문 폭), 색, 글자 |
| 6~7 | 간격·모서리·그림자·움직임, 공용 클래스 |
| 8~9 | 아이콘, 로고 |
| 10~13 | 화면 패턴, 상태, 문구, 접근성 |
| 14 | 화면 목록 |

## 1. 두 가지 모양

화면은 두 가지 모양 중 하나로 만든다. 모양마다 토큰과 공용 클래스가 따로 있고, **한 화면에서는 한 묶음만 쓴다.**

| | 기본 묶음 | b 묶음 |
| --- | --- | --- |
| 모양 | 흰 바탕 + 회색 단계, 각진 상자, 색은 글자에만 | 흰 바탕 + 보라 강조, 둥근 모서리(6~14px), 선으로 나눈 촘촘한 목록 |
| 토큰 | 앞머리 없음 (`--color-*`, `--gray-*`, `--accent-*`, `--text-*`, `--space-*`) | `--b-*` |
| 공용 클래스 | `styles/components.css` (`.btn`, `.chip`, `.card` …) | `styles/components-b.css` (`.b-btn`, `.b-chip`, `.b-tag` …) |
| 본문 글자 | 15px, 줄 간격 1.5 | 14px, 줄 간격 1.55 |
| 쓰는 화면 | 헤더, 푸터, 밈 검색, 플랫폼별 트렌드 순위, 트렌드 피드, 마이페이지, 관리자, 비밀번호 찾기, 404 | 사이드바, 메인, AI 챗봇, 호·불호 평점, 트렌드 아이템, 로그인·회원가입, 신고 모달 |

- 어느 화면이 어느 묶음인지는 [14. 화면 목록](#14-화면-목록)에 있다. 새 화면은 같은 메뉴의 기존 화면과 같은 묶음으로 만든다.
- 포인트 내역(`/mypage/points`)만 세 번째 토큰 묶음 `--c-*`(보라색 면, 큰 둥근 모서리 12~20px)를 쓴다. 공용 클래스는 없고 그 화면의 CSS Module에만 쓴다. 다른 화면으로 넓히지 않는다.
- 묶음을 섞는 예외는 두 곳뿐이다. 평점 목록의 카테고리 선택(`RatingCategoryNav`)은 b 화면 안에서 기본 묶음을 쓰고, 신고 모달은 어느 화면에서 열어도 b 묶음이다.

공통 원칙:

| 원칙 | 뜻 |
| --- | --- |
| 흰 바탕이 기본이다 | 페이지 배경은 흰색이다. 회색 면은 묶음을 구분할 때만 쓴다. 라이트 모드만 쓴다. |
| 가장 중요한 버튼은 잉크색이다 | 주 버튼, 고른 탭·칩, 현재 페이지 번호는 잉크색(`--gray-900` / `--b-ink`) 면에 흰 글자다. |
| 선은 가늘고 옅게 | 구분은 1px 선(`--color-border` / `--b-line`)이나 여백으로 한다. |
| 그림자는 뜬 것에만 | 메뉴·모달처럼 화면 위에 뜨는 것에만 그림자를 쓴다. 카드는 테두리로 구분한다. |
| 브랜드 그라데이션은 아껴 쓴다 | 로고, 메인 제목의 강조 낱말, 프로필 기본 이미지, 1위 숫자, 피드의 인기 클러스터 칩(테두리, 고른 칩의 반투명 면)처럼 정해진 곳에만 쓴다. 넓은 배경으로 깔지 않는다. |
| 이미지 자리는 회색 면이다 | 그림이 없는 썸네일은 꾸밈 그라데이션 없이 회색 면(`--color-bg-strong` / `--b-bg-3`)에 아이콘을 둔다. |

## 2. 파일 구성

| 위치 | 내용 |
| --- | --- |
| `styles/tokens.css` | 디자인 토큰(CSS 변수). 색·글자·간격 값은 여기에만 둔다. 기본 묶음, `--b-*`, `--c-*` 순서로 들어 있다. |
| `styles/base.css` | 태그 기본값(초기화, 본문 글꼴, 초점 테두리, 동작 줄이기). |
| `styles/components.css` | 기본 묶음의 공용 클래스. |
| `styles/components-b.css` | b 묶음의 공용 클래스. 모든 이름이 `b-`로 시작한다. |
| `app/**/*.module.css` | 그 화면·컴포넌트에서만 쓰는 배치. 파일은 컴포넌트 옆에 같은 이름으로 둔다. |
| `components/Icon.tsx` | 아이콘 |
| `components/Logo.tsx` | 로고 |
| `components/Modal.tsx`, `components/BModal.tsx` | 모달(기본 묶음 화면 / b 묶음 화면) |
| `components/ReportButton.tsx`, `components/ReportModal.tsx` | 신고 버튼과 신고 모달 |
| `components/SaveButton.tsx` | 상세 화면의 저장 버튼(b 묶음 화면) |
| `components/BToast.tsx` | 짧은 알림(토스트) |
| `components/Pagination.tsx` | 페이지 번호 |
| `public/assets/logo/mark.svg` | 로고 마크 |

스타일을 쓰는 규칙:

- **모양은 공용 클래스, 배치는 CSS Module.** 버튼·칩·카드처럼 여러 화면에 나오는 모양은 공용 클래스를 쓴다. 그 화면만의 격자·간격·정렬은 컴포넌트 옆의 `*.module.css`에 쓴다.
- **값은 토큰으로.** CSS에 `#222`, `13px` 같은 값을 직접 적지 않고 `var(--color-text)`, `var(--b-fs-small)`을 쓴다. 토큰에 없는 값이 필요하면 가까운 토큰을 쓰고, 정말 없으면 `tokens.css`에 추가한다.
- **인라인 `style`은 계산한 값에만.** 비율 막대의 폭, 비율에 따른 탭 폭처럼 데이터로 정해지는 값만 인라인으로 둔다.
- 공용 클래스와 모듈 클래스는 같이 쓴다: ``className={`card ${styles.question}`}``, ``className={`b-wrap ${styles.wrap}`}``
- 공용 클래스의 값을 모듈에서 덮어쓸 때는 선택자를 한 단계 더 구체적으로 적는다(`header.head`, `.account .accountButton`). 전역 CSS가 모듈 CSS보다 나중에 불려서, 같은 무게의 선택자면 공용 클래스가 이긴다.
- 같은 모양이 두 화면 이상에서 필요해지면 공용 CSS로 옮기고 이 문서에 적는다.

## 3. 틀

```
┌────────────────────────── 헤더 (화면 폭 전체, 60px) ──────────────────────────┐
│ 로고                                                    알림 · 닉네임 · 로그아웃 │
├───────────┬────────────────────────────────────────────────────────────────┤
│ 사이드바    │ 본문                                                            │
│ 240px      │                                                                │
│ (붙어 따라옴) │ 푸터 (본문 칸 안)                                                 │
└───────────┴────────────────────────────────────────────────────────────────┘
```

- **헤더**(`app/_components/SiteHeader.tsx`): 화면 위에 붙고(`position: sticky`) 화면 폭을 다 쓴다. 높이 `--header-height` 60px(모바일 56px), 좌우 `--header-gutter` 20px. 왼쪽에 로고, 오른쪽에 계정 버튼(로그인했으면 알림·닉네임·로그아웃)만 둔다. 메뉴는 헤더에 두지 않는다.
- **사이드바**(`app/_components/SiteSidebar.tsx`): 1024px 이상에서 헤더 아래 왼쪽에 붙어 따라온다. 폭 `--sidebar-width` 240px, 스크롤바는 보이지 않는다. 구역은 서비스 메뉴 → 지금 많이 찾는 단어 → 내 공간 순서다. 아직 화면이 없는 메뉴는 누를 수 없게 하고 "준비 중"을 붙인다.
- 헤더와 사이드바의 크기·여백·글자 크기는 서로 맞춰 정한 값이다(메뉴 한 줄 38px, 아이콘 24px, 15px/600 등). 바꿀 때는 두 CSS 파일(`SiteHeader.module.css`, `SiteSidebar.module.css`)의 머리말을 먼저 읽는다.
- **사이드바가 없는 화면**: 관리자(`/admin`, 헤더·푸터도 없고 자체 메뉴를 쓴다)와 로그인·로그인 확인·회원가입·비밀번호 찾기·탈퇴 완료.
- **푸터**(`SiteFooter.tsx`)는 본문 칸 안에 둔다. 사이드바가 화면 높이만큼 붙어 있어서 그 아래로 깔리지 않게 하려는 것이다.

화면 폭 기준:

| 폭 | 바뀌는 것 |
| --- | --- |
| 1024px 이상 | 사이드바가 보인다. 본문 + 보조 단 2단. |
| 768~1023px | 사이드바를 숨기고 하단 고정 내비 5개를 보인다. 헤더는 데스크톱 헤더 그대로다. 보조 단은 본문 아래로 내린다. |
| 767px 이하 | 모바일 헤더(왼쪽 홈 버튼, 오른쪽 로그인/로그아웃) + 하단 고정 내비 5개. 여러 단은 한 단으로 쌓는다. |

- 모바일 헤더는 아래로 내리면 화면 밖으로 숨고, 위로 올리면 다시 나온다. 키보드 초점이 헤더 안에 있으면 숨기지 않는다.
- 하단 내비 높이(`--bottom-nav-height` 60px)만큼은 푸터가 비워 준다. 화면 아래에 고정하는 요소를 새로 만들면 1023px 이하에서 이 높이를 더해 띄운다.
- 화면 옆에 붙어 따라오는 단은 `top: calc(var(--header-height) + …)`로 헤더 아래에 붙인다.
- 미디어 쿼리는 큰 화면 기준으로 쓰고 좁은 화면에서 덮어쓴다. 기본 묶음 화면은 `767px`·`1023px`, b 묶음 화면은 본문과 보조 단을 쌓는 `900px`을 주로 쓴다(메인은 `1080px`·`600px`도 쓴다). 칸 수가 본문 폭에 달린 격자는 컨테이너 쿼리를 쓴다(트렌드 피드 전체 탭).

### 본문 폭

주요 화면의 본문은 같은 폭(최대 1440px)과 같은 여백(좌우 24px, 위 40px, 아래 80px. 모바일은 좌우 16px, 위 24px, 아래 48px)을 쓴다. 그래서 화면을 옮겨 다녀도 제목이 같은 자리에서 시작한다.

| 묶음 | 뼈대 | 최대 폭 | 쓰는 화면 |
| --- | --- | --- | --- |
| 기본 | `<main className="page container">` | 1440px | 기본 묶음의 모든 화면 |
| 기본 | `.container-medium` / `.container-narrow` | 1040px / 760px | 한 줄이 길면 안 되는 고르기·읽기 화면, 입력 폼 |
| b | `<main className="b-page b-page-wide"><div className="b-wrap">` | 1440px | 메인, AI 챗봇, 호·불호 평점, 트렌드 아이템 |
| b | `<main className="b-page b-page-auth"><div className="b-authw">` | 440px, 가운데 | 로그인, 회원가입 |

- `.b-wrap`은 구역을 세로로 쌓는 상자다(구역 사이 36px. 목록·상세 화면은 모듈에서 18~20px로 줄인다).
- `.b-page-wide`가 없으면 `.b-wrap`은 1120px(`.b-wrap-list` 960px, `.b-wrap-read` 860px)이다. `.b-page-wide`가 있으면 이 값들을 덮어써서 모두 1440px가 된다.
- 폭이 넓어 한 줄이 길어지면 폭을 줄이지 말고 칸을 나눈다(목록은 격자, 상세는 본문 + 보조 단).

기본 묶음 화면의 뼈대:

```tsx
<main className="page container">
  <header className="page-head">
    <div>
      <h1 className="page-title">최근 등록된 문서</h1>
    </div>
  </header>

  <section className="section">
    <div className="section-head">
      <h2 className="section-title">추천 아이템<span className="section-count">3</span></h2>
      <Link href="…" className="section-more">전체 보기 <Icon name="chevron-right" size={14} /></Link>
    </div>
    …
  </section>
</main>
```

b 묶음 화면의 뼈대:

```tsx
<main className="b-page b-page-wide">
  <div className={`b-wrap ${styles.wrap}`}>
    <header className="b-toolbar">
      <h1 className="b-h-page b-h-page-lg">트렌드 아이템</h1>
      <Link href="/item/new" className="b-btn b-btn-pri">
        <Icon name="plus" size={16} /> 질문하기
      </Link>
    </header>
    …
  </div>
</main>
```

주요 기능 화면(밈 검색, 플랫폼별 트렌드 순위, 트렌드 피드, 호·불호 평점, 트렌드 아이템)의 제목 아래에는 서비스를 소개하는 문구를 두지 않는다. 밈 검색의 검색 방식 안내처럼 쓰는 법을 알리는 문장은 둘 수 있다.

## 4. 색

화면 CSS에서는 색 값을 직접 적지 않고 토큰을 쓴다.

### 기본 묶음

회색 단계(`--gray-0` 흰색 ~ `--gray-900` #222)를 직접 쓰기보다 아래 쓰임새별 이름을 먼저 쓴다.

| 토큰 | 쓰임 |
| --- | --- |
| `--color-bg` / `-subtle` / `-muted` / `-strong` | 배경: 흰색 / 옅은 면(패널, 푸터, 표 머리) / 알약·올림 / 빈 그림 자리 |
| `--color-bg-inverse` | 짙은 면(주 버튼) |
| `--color-text` / `-secondary` / `-tertiary` / `-disabled` | 글자: 본문 / 설명 / 날짜·개수 / 비활성 |
| `--color-text-inverse` / `-inverse-secondary` | 짙은 면 위의 글자 |
| `--color-border` / `-strong` / `-ink` | 선: 기본 / 입력칸 / 강조 |
| `--color-danger` / `-bg` / `-border` | 오류, 삭제, 안 읽은 알림 수 |
| `--color-age-all` / `-12` / `-15` / `-19` | 영상물 등급 표시 |

포인트 색은 **글자에만** 쓴다. 로고 마크의 다섯 색을 흰 바탕에서 읽히도록 짙게 한 것이다(모두 4.5:1 이상).

| 토큰 | 클래스 | 쓰임 |
| --- | --- | --- |
| `--accent-violet` | `.text-violet` | 기본 포인트. 핵심 낱말·개수·현재 값, AI 표시(`sparkle` 아이콘, `.badge-ai`) |
| `--accent-pink` | `.text-pink` | 호·동의·좋아요 |
| `--accent-blue` | `.text-blue` | 출처·링크(사이트 주소) |
| `--accent-mint` | `.text-mint` | 포인트 적립·완료(저장했습니다) |
| `--accent-peach` | `.text-peach` | 순위·인기(1~3위 숫자) |

- 숫자나 낱말 하나에 쓴다. 문장 전체, 제목, 배경, 테두리에는 쓰지 않는다. 한 카드에 두 가지를 넘기지 않는다.
- 쓰임이 표에 없으면 색을 새로 고르지 말고 `--accent-violet`을 쓰거나 잉크색 굵은 글자로 둔다.

### b 묶음

| 토큰 | 값 | 쓰임 |
| --- | --- | --- |
| `--b-bg` / `--b-bg-2` / `--b-bg-3` | `#ffffff` / `#f7f7f9` / `#f0f0f4` | 기본 바탕 / 검색창·올림 / 고른 상태·태그·구간 선택 바탕·빈 그림 자리 |
| `--b-line` / `--b-line-2` | `#e8e8ee` / `#dcdce4` | 얇은 경계선 / 입력칸·보조 버튼 테두리 |
| `--b-ink` / `--b-ink-2` / `--b-ink-3` | `#1e1f24` / `#5b5d68` / `#9294a0` | 본문·주 버튼 / 보조 글자 / 메타·설명(12px 이하에만) |

강조색은 면에도 쓸 수 있지만 **역할이 정해져 있다.** 옅은 바탕(`-50`)과 짝으로 쓴다.

| 토큰 | 값 | 역할 |
| --- | --- | --- |
| `--b-purple` (`--b-purple-50`) | `#6e56f0` | 선택, 포커스, 링크, 현재 메뉴 아이콘, 한 화면의 핵심 행동 버튼(`.b-btn-brand`) |
| `--b-pink` (`--b-pink-50`) | `#e8508a` | 좋아요·공감, 호 비율, 순위 상승, 오류, 삭제 |
| `--b-mint` (`--b-mint-50`) | `#14a58c` | 추천 있음·해결, 완료 안내 |
| `--b-yellow` (`--b-yellow-50`) | `#e5a515` | 별점, 주의 안내(글자는 `--b-yellow-ink`, 태그 글자는 `--b-yellow-tag`) |

- 호·불호 비율 막대: 호는 `--b-pink`, 불호는 `--b-neutral-bar`.
- 순위 변화: 상승은 `--b-pink`, 하락은 `--b-purple`.
- 플랫폼은 브랜드 로고 대신 색 점 + 이름으로 표시한다(`.b-plat`, `--b-plat-*`).
- 관람 등급: `--b-age-19` / `-15` / `-12` / `-all`.
- 브랜드 그라데이션(`--b-grad`)을 글자에 쓸 때는 `background-clip: text`와 `filter: saturate(1.6) brightness(0.85)`로 읽히게 짙게 한다.

### 포인트 내역 (`--c-*`)

보라색 면(`--c-purple`) 위의 흰 글자, 옅은 회색 면(`--c-bg-soft`), 거래 종류별 알약 색(충전 `--c-purple`, 사용 `--c-blue`, 적립 `--c-orange`와 각각의 `-50`), 입력 오류(`--c-red`)를 쓴다. 값은 `tokens.css`에 있다.

## 5. 글자

글꼴은 **Pretendard** 하나다(`--font-sans`). npm `pretendard` 패키지를 `app/layout.tsx`에서 불러 직접 호스팅한다. 외부 CDN 글꼴이나 다른 웹폰트 파일을 넣지 않는다. 받지 못하면 기기의 글꼴(Apple SD Gothic Neo, 맑은 고딕 등)로 보인다.

| 기본 묶음 토큰 | 크기 | 쓰임 |
| --- | --- | --- |
| `--text-4xl` | 40px | 밈 검색의 제목, 검색 결과의 단어 |
| `--text-3xl` | 30px | 화면 제목(`.page-title`, `.b-h-page-lg`) |
| `--text-2xl` | 24px | 상세 화면의 글 제목, 큰 숫자, 모바일의 화면 제목 |
| `--text-xl` | 20px | 구역 제목(`.section-title`), 모달 제목 |
| `--text-lg` | 17px | 카드 제목 |
| `--text-base` | 15px | 본문(기본) |
| `--text-md` | 14px | 버튼, 알약, 목록의 설명 |
| `--text-sm` | 13px | 날짜, 개수, 보조 정보 |
| `--text-xs` | 12px | 배지, 썸네일 위 글자 |

| b 묶음 토큰 | 크기 / 굵기 | 쓰임 |
| --- | --- | --- |
| `--b-fs-display` | 34 / 700 | 메인의 큰 제목(600px 이하 26) |
| `--b-fs-page` | 28 / 700 | 상세 화면의 글 제목(`.b-h-page`) |
| `--b-fs-section` | 17 / 700 | 구역 제목(`.b-h-sec`), 목록의 질문 제목 |
| `--b-fs-title` | 15 / 600 | 줄 목록의 제목 |
| `--b-fs-body` | 14 / 400 | 본문(줄 간격 1.55) |
| `--b-fs-small` | 13 | 보조 정보, 작은 버튼 |
| `--b-fs-meta` | 12 / 500 | 메타(작성자 · 날짜 · 개수) |
| `--b-fs-label` | 11 / 600 | 태그 |

- **화면 제목은 어느 묶음이든 30px(모바일 24px), 굵기 700이다.** 기본 묶음은 `.page-title`, b 묶음의 목록 화면은 `.b-h-page.b-h-page-lg`를 쓴다.
- 굵기: 본문 400, 버튼·라벨 600, 제목 700. 800은 순위 숫자·통계 숫자처럼 숫자를 크게 보일 때만 쓴다.
- 줄 간격(기본 묶음): 제목 1.3, 본문 1.5, 긴 글 1.7. 자간: 본문 -0.01em, 제목 -0.02em.
- 숫자가 세로로 나란히 놓이거나 값이 바뀌는 곳(순위, 개수, 시간)은 `.num`으로 폭을 맞춘다.
- 한글은 단어 중간에서 줄이 바뀌지 않는다(`word-break: keep-all`).
- 긴 글은 `.clamp-1`·`.clamp-2`·`.clamp-3`으로 줄 수를 자른다. 한 줄은 `.truncate`.
- 12px보다 작은 글자를 쓰지 않는다(태그 11px, 하단 내비 이름 11px만 예외).

## 6. 간격·모서리·그림자·움직임

- 간격은 4px 단위다. 기본 묶음은 토큰으로 쓴다: `--space-1`(4) `2`(8) `3`(12) `4`(16) `5`(20) `6`(24) `8`(32) `10`(40) `12`(48) `16`(64) `20`(80).
  - 요소 안 8~16px / 카드 안쪽 여백 24px(모바일 16px) / 카드 사이 12~16px / 구역 사이 36~48px

모서리:

| 묶음 | 규칙 |
| --- | --- |
| 기본 | 상자는 기본이 각지다(`border-radius`를 적지 않는다). 둥글리기로 정한 상자에만 토큰을 쓴다: `--radius-sm` 4px(등급 표시, 문장 속 코드), `--radius-md` 12px(영상 썸네일, 평점 대분류 칸, 구간 선택), `--radius-lg` 16px(순위 카드, 직접 검색 상자), `--radius-xl` 24px(밈 검색의 AI 입력창), `--radius-full`(알약 버튼·알약, 원, 스위치). |
| b | `--b-r-1` 6px(버튼, 입력칸), `--b-r-2` 10px(썸네일, 목록 상자, 패널), `--b-r-3` 14px(검색 상자, 팝업, 폼 상자), `--b-r-pill`(칩). |

- 그림자: 기본 묶음 `--shadow-sm`(고른 구간 버튼) / `--shadow-md`(메뉴) / `--shadow-lg`(모달), b 묶음 `--b-shadow-seg` / `--b-shadow-menu` / `--b-shadow-pop`. 카드에는 쓰지 않는다.
- 움직임은 상태가 바뀐 것을 알리는 짧은 것만 쓴다. 꾸미려는 움직임은 넣지 않는다.
  - 예외: 서비스 소개(`/intro`)의 미니 화면은 기능을 쓰는 순서를 보여 주는 설명용 애니메이션이다. 움직임 줄이기 설정이면 끄고 마지막 장면만 보인다.
  - 색·테두리 전환: 120ms(`--duration-fast`) / 0.15s(`--b-t-fast`)
  - 접고 펴기처럼 높이가 바뀌는 전환: 320ms(`--duration-slow`)
  - b 묶음의 버튼·공감 버튼은 누를 때 `scale(0.96)`
  - 팝업은 배경 0.16s 페이드 + 상자가 아래에서 올라오며 0.2s, 토스트는 1.8초
  - 헤더 로고는 올리면 마크의 색이 0.8초 동안 흐른다(`<Logo flow />`)
  - `prefers-reduced-motion`이면 `base.css`가 모두 끈다.

## 7. 공용 클래스

### 7.1 기본 묶음 (`styles/components.css`)

| 종류 | 클래스 | 쓰임 |
| --- | --- | --- |
| 버튼 | `.btn` + `.btn-primary`(잉크색 면. 한 구역에 하나) / `-secondary`(흰 면 + 테두리) / `-soft`(옅은 회색 면) / `-ghost`(글자만) / `-danger`(빨간 글자·테두리) | 크기 `.btn-sm`(32px) / 기본(40px) / `.btn-lg`(52px). `.btn-pill`, `.btn-block`, `.btn-icon`(`aria-label` 필수) |
| 알약 | `.chip` (`-sm` 30px / 기본 36px / `-lg` 46px), `.chip-static`, `.chip-outline` | 고르는 것: 필터, 소분류, 키워드. 묶음은 `.chip-group`(줄바꿈), `.chip-scroll`(한 줄, 좌우로 밀기) |
| 배지 | `.badge`, `.badge-ink`, `.badge-outline`, `.badge-danger`, `.badge-ai` | 누르지 않는 짧은 글자(상태, 분류). 알약과 구분되게 각지다 |
| 탭 | `.tabs` > `.tab` | 화면 안의 큰 갈래(순위 플랫폼) |
| 구간 선택 | `.segmented` > `.segment` | 둘·셋 중 하나를 고르는 작은 전환(전체/숏폼/롱폼, AI에게 묻기/직접 검색) |
| 입력 | `.field` > `.field-label` + `.input` / `.select` / `.textarea` + `.field-hint` / `.field-error`, `.check`, `.search-field` | `.input`·`.select`는 48px(`-sm` 40px). 오류는 `aria-invalid="true"` + `.field-error` |
| 면 | `.card`(+ `.card-pad`, `.card-link`), `.panel`, `.notice`(+ `.notice-danger`), `.quote`, `.stat`, `.list-divided` | 카드 안에 카드를 넣지 않는다. 한 번 더 묶어야 하면 `.panel`이나 가로선을 쓴다 |
| 그림 | `.thumb` + `.ratio-16x9` / `-9x16` / `-3x4` / `-1x1` / `-4x3`, `.thumb-label`, `.avatar`(`-sm` 28 / 기본 36 / `-lg` 56 / `-xl` 96) | 그림이 없으면 `.thumb` 안에 `<Icon name="image" />`. 프로필 사진이 없으면 닉네임 첫 글자 |
| 숫자 | `.meter` > `.meter-fill`, `.stars`, `.rank` | 호·불호 막대는 명암으로 구분하고 양옆에 비율을 적는다. 별은 노란색을 쓰지 않는다 |
| 글 아래 행동 | `.action` | 공감, 답글, 신고. 누른 상태는 `aria-pressed="true"` |
| 길잡이 | `.breadcrumb`, `.meta`, `.pagination` | 경로, 글 정보 한 줄(가운뎃점으로 구분), 페이지 번호 |
| 상태 | `.empty`(+ `.empty-title`), `.skeleton` | 비어 있음, 불러오는 중 |
| 위에 뜨는 것 | `.popover`, `.modal` | 메뉴, 모달(`components/Modal.tsx`) |
| 표 | `.table-wrap` > `.table` | 관리자 |
| 보조 | `.sr-only`, `.truncate`, `.clamp-1~3`, `.num`, `.text-secondary`, `.text-tertiary`, `.text-danger`, `.divider`, `.text-gradient` | |

고른 상태는 클래스가 아니라 **속성**으로 알리고 스타일도 그 속성에 건다: 링크는 `aria-current="page"`, 버튼은 `aria-pressed="true"`, 숨긴 `input`을 감싼 `label`은 `:checked`.

```tsx
<button type="submit" className="btn btn-primary btn-lg btn-block">재설정 링크 보내기</button>

<label className="field">
  <span className="field-label">닉네임</span>
  <input className="input" name="nickname" aria-invalid={Boolean(error)} />
  {error && <span className="field-error">{error}</span>}
</label>

<p>동의자 <b className="text-pink num">{agreeCount}</b>명</p>
```

갈래가 화면 전체를 바꾸면 탭, 목록을 좁히면 알약, 보는 방식만 바꾸면 구간 선택을 쓴다.

### 7.2 b 묶음 (`styles/components-b.css`)

| 종류 | 클래스 | 쓰임 |
| --- | --- | --- |
| 틀 | `.b-page`(+ `.b-page-wide`, `.b-page-auth`), `.b-wrap`, `.b-authw`, `.b-authbox`, `.b-auth-head`, `.b-auth-alt` | [3. 틀](#본문-폭) 참고 |
| 글자 | `.b-h-page`(+ `.b-h-page-lg`), `.b-h-sec`, `.b-eyebrow`, `.b-sub`, `.b-mut`, `.b-fs-small`, `.b-fs-meta`, `.b-fw-normal` | 제목, 보조 글자(`--b-ink-2`), 옅은 글자(`--b-ink-3`) |
| 구역 머리 | `.b-secbar`(+ `.b-more`), `.b-toolbar` | 제목 + 더 보기 + 아래 선 / 양 끝에 놓는 줄 |
| 버튼 | `.b-btn` + `.b-btn-pri`(검정) / `-sec`(흰 면 + 테두리) / `-ghost`(글자만) / `-brand`(보라. 핵심 행동 하나에만) / `-danger`(분홍) | 높이 34px(`.b-btn-sm` 28 / `.b-btn-lg` 44), `.b-btn-block`. 아이콘만 있는 버튼은 `.b-ib`(`-sm`) |
| 구간 선택 | `.b-seg` > `button` / `a` | 정렬(공감순/최신순), 좋아요/싫어요 |
| 칩 | `.b-chip`, 묶음 `.b-chips` | 소분류, 인기 검색어. 고르면 검정 면 |
| 태그 | `.b-tag` + `-p`(보라) / `-k`(분홍) / `-m`(민트) / `-y`(노랑) / `-admin`(검정) | 누르지 않는 짧은 표시. `.b-age`(+ `-19` / `-15` / `-12` / `-all`), `.b-plat` |
| 탭 | `.b-utabs` | 밑줄 탭(아이템 대분류) |
| 입력 | `.b-field` > `.b-lab` + `.b-input` / `.b-select`(`-sm`) / `.b-textarea` + `.b-hint` / `.b-err`, `.b-req`, `.b-check`, `.b-ro`, `.b-formcol`, `.b-optg` > `.b-opt` | 입력칸 40px. 오류는 `aria-invalid="true"` + `.b-err` |
| 안내 | `.b-note`(노랑, 주의) + `.b-note-err`(분홍) / `.b-note-ok`(민트) | 한두 줄 안내 |
| 그림 | `.b-thumb`(+ `-v` 9:16 / `-sq` 1:1 / `-poster` 3:4), `.b-dur`, `.b-av`(`-sm`) | 썸네일, 영상 길이, 프로필 기본 이미지 |
| 숫자 | `.b-ratio` > `.b-ratio-l` + `.b-ratio-d`, `.b-stars` | 호·불호 비율 막대(6px), 별점(노랑) |
| 글 아래 행동 | `.b-vote`(+ `.b-vote-ag`) | 공감·좋아요(누르면 분홍), 동의(누르면 민트) |
| 댓글 | `.b-thread` > `.b-cm`(+ `.b-cm-re`) > `.b-cm-w` + `.b-cm-body` + `.b-cm-m`, `.b-cbox` | 댓글·답글, 입력 한 줄 |
| 상세 배치 | `.b-split` > 본문 + `.b-aside`, `.b-kv`, `.b-rowlink` | 본문 + 오른쪽 보조 영역(300px, 900px 이하에서 아래로) |
| 길잡이 | `.b-crumb`, `.b-meta` + `.b-dot`, `.b-pager` | 경로, 글 정보 한 줄, 페이지 번호 |
| 상태 | `.b-empty`(+ `.b-empty-em`), `.b-loading`, `.b-skel`, `.b-blur` | 비어 있음, 점 3개 로딩, 자리 표시, 가려진 내용 |
| 위에 뜨는 것 | `.b-layer` > `.b-modal`(+ `-wide`) > `.b-modal-h` + `.b-m-act`, `.b-reason`, `.b-toast` | 팝업(`components/BModal.tsx`), 신고 사유 한 줄, 토스트 |

```tsx
<Link href="/item/new" className="b-btn b-btn-pri"><Icon name="plus" size={16} /> 질문하기</Link>

<div className="b-field">
  <label htmlFor="title" className="b-lab">제목 <span className="b-req">*</span></label>
  <input id="title" className="b-input" aria-invalid={Boolean(error)} />
  {error && <span className="b-err">{error}</span>}
</div>

<span className={`b-tag ${count > 0 ? "b-tag-m" : "b-tag-p"}`}>{answerLabel(count)}</span>
```

### 7.3 묶음과 상관없이 쓰는 컴포넌트

| 컴포넌트 | 쓰는 법 |
| --- | --- |
| `Pagination` | `<Pagination currentPage={page} totalPages={total} />`. b 묶음 화면은 `variant="b"`. 한 화면만 모양이 다르면 `classNames`로 모듈 클래스를 넘긴다(포인트 내역). |
| `Modal` / `BModal` | 제목 → 핵심 설명 → 아래쪽 버튼(보조 행동 먼저, 주 행동 마지막). 기본 너비 430px. `window.confirm` 대신 쓴다. 기본 묶음 화면은 `Modal`, b 묶음 화면은 `BModal`. |
| `ReportButton` | 다른 사람이 쓴 글(의견, 댓글, 후기, 질문) 옆의 "신고". 버튼 모양은 그 화면에 맞춰 `className`으로 넘긴다(`"action"` 또는 `"b-btn b-btn-ghost b-btn-sm"`). 신고 API가 있는 대상은 `target.path`를 넘기고, 없으면 비워 둔다(모달이 준비 중이라고 알린다). 내가 쓴 글에는 두지 않는다. |
| `useBToast` | `const [toast, showToast] = useBToast();` 짧은 결과 알림("링크를 복사했어요"). b 묶음 화면에서 쓴다. |

## 8. 아이콘

`components/Icon.tsx` 하나만 쓴다. 24×24 격자의 선 아이콘이고, 색은 글자색을 따른다. 이모지를 아이콘으로 쓰지 않는다.

```tsx
<Icon name="search" />            {/* 기본 20px */}
<Icon name="heart" size={16} />   {/* 글자 옆 */}
```

| 묶음 | 이름 |
| --- | --- |
| 서비스 메뉴 | `search` `trend` `feed` `rating` `item` `home` |
| 방향 | `chevron-left` `chevron-right` `chevron-up` `chevron-down` `arrow-left` `arrow-right` `arrow-up-right` `caret-up` `caret-down` `reply` |
| 행동 | `close` `plus` `minus` `check` `edit` `trash` `share` `link` `external` `copy` `send` `refresh` `logout` `sort` `settings` `list` `grid` `more` `grip` |
| 반응 | `heart` `heart-fill` `thumb-up` `thumb-down` `star` `star-fill` `bookmark` `bookmark-fill` `comment` `flag` |
| 대상 | `bell` `user` `users` `lock` `unlock` `eye` `clock` `calendar` `image` `play` `globe` `tag` `layers` `dashboard` `point` `sparkle` `shield` |
| 평점 대분류 | `film`(미디어) `utensils`(푸드) `music`(음악) `book`(도서·웹툰) `gamepad`(게임) `pin`(장소). 전체는 `grid` |
| 알림 | `info` `alert` |

- 크기: 글자 옆 16px, 버튼 안 16~18px, 단독 20px, 내비·사이드바 22~24px. 14px 이하로 줄이면 `strokeWidth={2}`.
- 아이콘만 있는 버튼은 버튼에 `aria-label`을 붙인다.
- 새 아이콘은 `Icon.tsx`의 `ICONS`에 같은 규칙(24 격자, 선 1.75, 둥근 끝)으로 추가하고 위 표에 적는다.
- `sparkle`은 AI 기능에만 쓴다. 분류 아이콘도 이 파일에서 쓰고 화면마다 SVG 파일을 따로 두지 않는다.

## 9. 로고

`components/Logo.tsx`를 쓴다. 이미지를 직접 불러 쓰지 않는다.

```tsx
<Logo />                          {/* 마크 + 워드마크, 마크 높이 28px */}
<Logo variant="mark" size={24} /> {/* 마크만: 모바일 헤더의 홈 버튼 */}
<Logo size={24} flow />           {/* 감싼 링크에 올리면 마크 색이 흐른다. 헤더만 쓴다 */}
```

- 마크는 `public/assets/logo/mark.svg`(가로:세로 30:20), 워드마크는 `Logo.tsx` 안의 도형이다. 워드마크 색은 글자색(`currentColor`)을 따른다.
- 가로형에서 워드마크 높이는 마크 높이의 0.78배, 사이 간격은 0.23배다(`Logo.tsx`가 계산한다).
- 쓰는 크기(마크 높이): 헤더·푸터 24px.
- 로고 둘레에는 마크 높이의 절반만큼 빈 공간을 둔다.
- 하지 않는 것: 비율을 바꿔 늘이기, 워드마크 색 바꾸기, 마크 위에 글자 얹기.
- `flow`의 색 흐름은 `mark.svg` 위에 같은 모양으로 오려 낸 그라데이션 층을 겹쳐 만든다. `mark.svg`의 도형을 바꾸면 `Logo.module.css`의 마스크도 같이 고친다.

## 10. 화면 패턴

### 목록 화면 (트렌드 아이템, 호·불호 평점)

- 위에서부터: 제목 줄(오른쪽에 주 행동) → 분류 고르기 → 도구 줄 → 목록 → 페이지 번호.
- 분류: 아이템은 밑줄 탭(`.b-utabs`) + 소분류 칩(`.b-chip`). 평점은 아이콘 칸 + 소분류 알약이고, 아이콘 칸은 넓은 화면에서 한 줄(7칸), 767px 이하 4칸×2줄, 479px 이하 '전체' 한 줄 + 3칸×2줄로 놓는다.
- 도구 줄: 왼쪽에 개수("질문 26개"), 오른쪽 끝에 정렬.
- **목록의 항목은 하나씩 테두리 상자로 나눈다**: `1px solid var(--b-line)`, 모서리 `--b-r-2`, 안쪽 여백 20px(900px 이하 16px), 상자 사이 12px. 올리면 테두리가 `--b-line-2`로 짙어진다. 상자 안에서 한 번 더 나눌 때는 가는 선을 쓴다.
- 항목 안: 태그(분류, 상태) → 제목 → 미리보기 2줄 → 메타(`.b-meta`).

### 상세 화면

- b 묶음: 본문(왼쪽) + 보조 영역(오른쪽 300px, `.b-split`). 900px 이하에서는 보조 영역이 본문 아래로 내려간다. 맨 위에 경로(`.b-crumb`), 맨 아래에 "목록으로"(`.b-btn-sec`).
- 밈 검색 결과·의견 상세(기본 묶음)는 반대로 놓는다: 왼쪽 360px에 콘텐츠 정보(`SourceCard`), 오른쪽에 의견. 왼쪽 칸은 의견을 읽는 동안 화면에 붙어 따라온다. 1023px 이하에서는 콘텐츠 정보 → 의견 순서로 쌓는다.
- 평점 상세의 "좋아한 사람들 / 싫어한 사람들" 탭은 폭을 실제 비율대로 나눈다(75% : 25%). 글자가 잘리지 않는 최소 폭은 지킨다.

### 트렌드 피드

- 탭은 전체 · 숏폼 · 롱폼 순서의 구간 선택이다.
- 전체 탭은 숏폼을 먼저, 그 아래 롱폼을 격자로 둔다. 숏폼은 두 줄, 롱폼은 네 줄까지만 보이고 나머지는 각 탭에서 본다. 한 줄의 칸 수는 본문 폭에 따라 정해진다(숏폼 한 칸 170px 이상, 롱폼 한 칸 300px 이상).
- 영상 썸네일은 회색 면 + 가운데 재생 표시, 오른쪽 위 플랫폼, 오른쪽 아래 길이.
- 알고리즘 클러스터 칩은 폭에 맞춰 줄을 바꾸고, 칩 사이는 4px(`--space-1`)다. 로그인 회원에게 인기 클러스터로 채운 칩(`mine` false)은 투명한 면에 브랜드 그라데이션 테두리(2px)이고, 올리면 다른 칩과 같은 회색 면(`--color-bg-strong`), 고르면 잉크색 대신 브랜드 그라데이션을 반투명(30%)하게 깐 면에 기본 글자색이다. 내 클러스터 칩과 비로그인 칩은 기본 알약이다.

### 접고 펴는 카드 (순위별 상세)

- `<details>`를 쓰지 않는다(접힌 내용을 바로 감춰 높이 전환을 걸 수 없다). 머리는 `<button aria-expanded aria-controls>`, 내용은 줄 높이를 `0fr ↔ 1fr`로 바꾸는 격자 상자로 만든다.
- 접힌 내용은 `visibility: hidden`으로 감춰 안의 링크가 Tab으로 잡히지 않게 한다.
- 자동으로 넘어가는 카드에는 화살표 왼쪽에 20px 고리를 둔다. 넘어가기까지 흐른 시간만큼 선이 차오르고, 멈춘 동안(마우스가 올라가 있거나 키보드로 보는 중)에는 빈 고리다.

### 댓글·후기

- 작성자(닉네임 600) + 날짜 → 본문 → 아래 행동 줄(공감, 답글, 신고).
- 답글은 들여 쓴다(기본 묶음은 `.panel`, b 묶음은 왼쪽 선 `.b-cm-re`).
- 입력칸은 목록 위에 둔다.
- 작성자가 가린 후기는 노랑 안내(`.b-note`) + "눌러서 보기"로 보인다.

### 폼 화면

- 로그인·회원가입: 가운데 좁은 폼(`.b-authw` 440px) 안에 테두리 상자(`.b-authbox`). 경로 → 제목 → 폼 상자 → 다른 화면 안내.
- 질문 작성: 한 줄 폼(`.b-formcol`, 최대 640px).
- 가입 후 추가정보: 한 화면에 질문 하나씩 묻는다(`.container-medium`). 진행 막대 → 질문 → 조건 안내 → 알약(`.chip-lg`) → 아래에 이전 / 건너뛰기 / 다음. 질문과 선택지는 백엔드 테이블에 있고(`GET /api/members/me/further`), 처음 넣는 목록은 `backend/src/main/resources/db/further-questions.sql`에 있다.
- 마이페이지 설정: 카드 위쪽에 입력칸, 아래 띠에 안내와 저장 버튼.
- 되돌리기 어려운 일(회원 탈퇴)은 설정 화면 안에서 펼치지 않고 따로 둔 화면에서 한다. 설정 화면에는 그 화면으로 가는 링크만 두고, 끝나면 완료 화면을 보인다. 메뉴에 없는 하위 화면은 `app/mypage/layout.tsx`의 `subpages`에 적어 경로와 고른 메뉴가 맞게 보이게 한다.
- 완료·안내 화면(메일 발송, 로그인 확인, 탈퇴 완료)은 가운데 좁은 폭에 아이콘 → 제목 → 한 줄 설명 → 안내 상자 → 다음 행동 순서로 놓는다(`app/_components/auth.module.css`).
- 브라우저 기본 말풍선 대신 입력칸 아래에 오류를 띄운다(`noValidate`).

### 관리자 메뉴

넓은 화면에서는 왼쪽 세로 목록, 767px 이하에서는 드롭다운(`select`, 높이 40px) 하나다.

### AI가 만든 내용

기본 묶음에서 AI가 만든 내용에는 `.badge-ai`를 붙이고, AI 입력창에는 `--accent-violet` 색 `sparkle` 아이콘을 둔다. 사람이 쓴 내용과 섞이지 않게 한다.

챗봇(`/chat`)은 대화창 하나만 둔다(대화 목록·제목 없음). 위에 남은 질문 수와 "대화 비우기", 가운데 대화(읽는 폭 720px), 아래 입력창을 놓고, 화면 높이에 맞춘 상자 안에서 메시지만 스크롤한다.

- 내 질문은 오른쪽 말풍선, AI 답변은 로고 마크 + 글 + 근거 문서 링크다. 근거 문서가 없으면 답변 위에 노랑 태그(`.b-tag-y`)로 알린다.
- 만드는 중에는 글 끝에 보라색 커서가 깜빡이고, 보내기 버튼이 정지로 바뀐다.
- 질문을 쓰는 곳(메인, 밈 검색, 챗봇)에는 질문이 Google Gemini로 전송된다는 안내를 둔다.

## 11. 상태

모든 누를 수 있는 요소는 아래 상태를 갖춘다.

| 상태 | 규칙 |
| --- | --- |
| 올림(호버) | 바탕이나 테두리가 한 단계 짙어진다. 호버만으로 정보를 보여 주지 않는다(모바일에는 호버가 없다). |
| 누름 | b 묶음의 버튼은 `scale(0.96)`. |
| 초점 | 키보드 초점(`:focus-visible`)만 테두리로 보인다. 기본 묶음은 잉크색 2px, b 묶음은 보라 2px. 입력칸은 테두리 색 + 옅은 고리(`--focus-ring` / `--b-focus-ring`). `outline: none`만 두지 않는다. |
| 고름 | `aria-current`·`aria-pressed`·`aria-selected`로 알리고 스타일도 그 속성에 건다. |
| 비활성 | `disabled` 속성. 흐리게(`opacity: 0.4`) 하고 `cursor: not-allowed`. 왜 못 누르는지 알 수 있으면 근처에 한 줄 안내를 둔다. |
| 불러오는 중 | 실제 내용과 같은 자리에 회색 상자(`.skeleton` / `.b-skel`)를 놓아 화면이 밀리지 않게 한다. 더 보기는 점 3개(`.b-loading`). |
| 오류 | 입력칸은 `aria-invalid="true"` + 아래 오류 문구. 요청 실패는 한두 줄 안내(`.notice-danger` / `.b-note-err`). 화면 일부만 실패하면 그 구역만 안내로 바꾸고 나머지는 그대로 둔다. |
| 비어 있음 | 무엇이 없는지 + 다음에 할 행동(`.empty` / `.b-empty`). |
| 준비 중 | 화면이나 API가 아직 없는 메뉴·기능은 누를 수 없게 하고 "준비 중"임을 알린다. 접수된 것처럼 보이게 하지 않는다. |
| 가려짐 | 잠긴 추천 이유는 `.b-blur`(흐림 + 선택 불가)로 두고 스크린 리더에서는 뺀다. |

## 12. 문구

- 짧게 쓴다. b 묶음 화면은 해요체로 쓴다. 예: "신고를 접수했어요", "아직 질문이 없어요".
- 빈 상태는 무엇이 없는지와 다음에 할 행동을 함께 쓴다. 예: "아직 질문이 없어요" → [질문하기]
- 확인 팝업 제목은 질문으로, 설명은 결과를 한 줄로 쓴다. 예: "추천 아이템을 열까요?" + 포인트가 얼마나 쓰이는지 한 줄.
- 예시 데이터로 채운 곳에는 코드에 `TODO(<도메인>)` 주석으로 어떤 API가 생기면 바꿀지 적는다.

## 13. 접근성

- 색만으로 뜻을 전하지 않는다. 호·불호는 글자와 비율을 같이 적고, 순위 변화는 기호(▲2, ▼1, –)를, 오류는 문구를 같이 적는다.
- 글자 대비: 본문은 `--color-text` / `--b-ink`, 보조는 `--color-text-secondary` / `--b-ink-2`. `--gray-400`과 `--b-ink-3`은 대비가 낮아 12px 이하 메타·안내 문구에만 쓰고, 꼭 읽어야 하는 정보(오류, 가격, 안내)에는 쓰지 않는다.
- 클릭되는 것은 `div` 대신 `button`이나 `a`로 만든다. 모든 기능을 Tab·Enter·Space로 쓸 수 있어야 한다.
- 모달은 브라우저 `<dialog>`를 쓴다(`Modal`, `BModal`). 열린 동안 초점이 모달 안에 머물고 Esc로 닫힌다. `BModal`은 입력칸이 있으면 첫 입력칸으로 초점을 옮긴다.
- 토스트는 `role="status"`, 오류 안내는 `role="alert"`.
- 그림에는 `alt`를 쓴다. 꾸밈 그림은 `alt=""`, 꾸밈 아이콘은 `aria-hidden`(`Icon`이 붙인다).
- 모든 입력칸에 `label`을 연결하고, 오류 문구는 `aria-describedby`로 연결한다.
- 누르는 것의 크기는 터치 화면에서 36px 이상으로 한다. 기본 묶음의 `.btn-sm`·`.chip-sm`·`.segment`·`.action`·페이지 번호는 `@media (pointer: coarse)`에서 자동으로 커지므로 화면 CSS에서 높이를 따로 줄이지 않는다.
- 제목은 화면에 `h1` 하나, 구역은 `h2`, 카드 제목은 `h3` 순서를 지킨다. 화면에 보이는 제목이 없으면 `.sr-only`로 둔다.

## 14. 화면 목록

| 주소 | 화면 | 묶음 |
| --- | --- | --- |
| `/` | 메인페이지 | b |
| `/lookup` | 밈 검색(AI에게 묻기 / 직접 검색) | 기본 |
| `/chat` | AI 챗봇(로그인 필요) | b |
| `/lookup/[slug]`, `/lookup/[slug]/[id]`, `/lookup/[slug]/new` | 밈 검색 결과, 의견 상세, 의견 쓰기 | 기본 |
| `/lookup/recents` | 최근 등록된 문서 | 기본 |
| `/ranking/[platform]/[category]` | 플랫폼별 트렌드 순위 | 기본 |
| `/feed`, `/feed/short`, `/feed/long` | 트렌드 피드(전체, 숏폼, 롱폼) | 기본 |
| `/rating`, `/rating/cate/…`, `/rating/[id]/like·dislike` | 호·불호 평점 | b (카테고리 선택만 기본) |
| `/item`, `/item/cate/…`, `/item/[id]`, `/item/new` | 트렌드 아이템 | b |
| `/login`, `/signup` | 로그인, 회원가입 | b |
| `/login-check` | 로그인 확인(재발급이 서버 오류로 실패했을 때 다시 확인한다. 헤더의 계정 버튼을 비운다) | 기본 |
| `/signup/further` | 가입 후 추가정보(한 화면에 질문 하나) | 기본 |
| `/forgot-password`, `/forgot-password/sent` | 비밀번호 찾기 | 기본 |
| `/mypage`, `/mypage/saved`, `/mypage/privacy`, `/mypage/clusters` | 마이페이지 | 기본 |
| `/mypage/withdrawal` | 회원 탈퇴(개인정보 설정에서 들어온다) | 기본 |
| `/mypage/further` | 사용자화 정보(개인정보 설정에서 들어온다) | 기본 |
| `/mypage/recent` | 최근 본 밈(내 활동에서 들어온다) | 기본 |
| `/withdrawn` | 회원 탈퇴 완료(로그아웃된 뒤라 `/mypage` 밖에 둔다) | 기본 |
| `/terms`, `/privacy-policy`, `/policy` | 이용약관, 개인정보 처리방침, 운영정책(내용은 `lib/policies.ts`, 회원가입 "보기" 팝업과 같음) | 기본 |
| `/intro` | 서비스 소개(사용법 슬라이드). 공통 헤더·사이드바·푸터 없이 따로 선 화면(`siteMenu.ts`의 `isStandalonePath`) | b |
| `/mypage/points` | 포인트 내역 | `--c-*` (마이페이지 틀은 기본) |
| `/admin/…` | 관리자(공통 헤더·사이드바·푸터 없음) | 기본 |
| 없는 주소 | 404(`app/not-found.tsx`) | 기본 |
| 신고 모달 | 의견·댓글·후기·질문의 "신고" | b |
