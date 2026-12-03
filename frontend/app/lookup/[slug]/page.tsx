import Link from "next/link";
import { Suspense } from "react";
import styles from "@/app/lookup/[slug]/page.module.css";
import OpinionCard from "@/app/lookup/_components/OpinionCard";
import OtherSources from "@/app/lookup/_components/OtherSources";
import SourceCard from "@/app/lookup/_components/SourceCard";
import WarningGate from "@/app/lookup/_components/WarningGate";
import { lookupHref, opinionHref } from "@/app/lookup/_lib/links";
import { first, readListPosition } from "@/app/lookup/_lib/searchParams";
import { OPINION_SORTS, type Meme, type MemeOpinion, type OpinionSort } from "@/app/lookup/_lib/types";
import Pagination from "@/components/Pagination";
import { serverFetch } from "@/lib/api/server";
import { ApiError, toUiPage, type PageResponse } from "@/lib/api/types";

// 와이어프레임: 밈 검색 - 결과
// 넓은 화면: 왼쪽에 단어가 나온 콘텐츠 정보(썸네일 위, 설명 아래), 오른쪽에 사람들이 남긴 의견(뜻) 카드.
// 좁은 화면: 콘텐츠 정보 → 의견 순서로 한 줄로 쌓는다.
// 와이어프레임에 없던 것: 경로(밈 검색 / 단어)와 큰 단어 제목, 다른 출처의 문서, 등록된 문서가 없을 때.
//
// 같은 단어라도 출처가 다르면 문서가 따로다. 보여 줄 문서는 이 순서로 고른다.
// 1. ?meme=3: 그 문서(다른 출처의 문서, 의견 상세의 "목록으로", 챗봇 근거에서 온다)
// 2. ?url=주소: 그 출처의 문서(직접 검색에서 사이트 주소를 넣었을 때)
// 3. 의견이 가장 많은 문서
// 1·2를 찾지 못해 다른 문서를 보일 때는 안내 문구를 띄운다.
// 고른 뒤의 링크(정렬, 페이지 번호, 의견 상세의 "목록으로")에는 문서 id를 붙인다. 그사이 의견 수가 바뀌어도 같은 문서를 본다.

const OPINION_PAGE_SIZE = 10;
/** 한 번에 불러오는 같은 단어의 문서 수 */
const MEME_SIZE = 20;

export default function LookupResultPage({ params, searchParams }: PageProps<"/lookup/[slug]">) {
  return (
    <Suspense fallback={<p className="empty">불러오는 중...</p>}>
      <LookupResult params={params} searchParams={searchParams} />
    </Suspense>
  );
}

async function LookupResult({ params, searchParams }: PageProps<"/lookup/[slug]">) {
  const [{ slug }, query] = await Promise.all([params, searchParams]);
  // params에는 인코딩된 값이 그대로 들어온다.
  const word = decodeURIComponent(slug);
  const sourceUrl = first(query.url)?.trim();

  let memes: Meme[];
  try {
    memes = (await serverFetch<PageResponse<Meme>>(`/api/lookup/memes?${new URLSearchParams({ q: word, size: String(MEME_SIZE) })}`))
      .content;
  } catch (error) {
    // 너무 길거나 쓸 수 없는 문자가 든 단어
    if (error instanceof ApiError && error.status === 400) {
      return <NoResult word={word} title="검색할 수 없는 단어예요" />;
    }
    throw error;
  }
  if (memes.length === 0) {
    return <NoResult word={word} title="아직 등록된 문서가 없어요" />;
  }

  const memeId = first(query.meme);
  const picked = await findById(memeId, memes);
  const bySource = !picked && sourceUrl ? await findBySource(word, sourceUrl) : null;
  const meme = picked ?? bySource ?? memes[0];
  const { sort, page } = readListPosition(query);

  let notice: string | null = null;
  if (memeId && !picked) {
    notice = "찾으시는 문서를 볼 수 없어 같은 단어의 다른 문서를 보여 드려요.";
  } else if (sourceUrl && !picked && !bySource) {
    notice = "입력한 사이트 주소로 등록된 문서는 아직 없어요. 같은 단어의 다른 출처 문서를 보여 드려요.";
  }

  const content = (
    <ResultBody
      meme={meme}
      others={memes.filter((other) => other.id !== meme.id)}
      sort={sort}
      // 찾던 문서 대신 다른 문서를 보일 때는 주소의 페이지가 그 문서의 것이 아니라서 처음부터 보인다
      page={memeId && !picked ? 0 : page}
      notice={notice}
    />
  );
  return (
    <main className="page container">
      <WordHeading word={meme.word} />
      {meme.warned ? (
        <WarningGate key={meme.word} word={meme.word}>
          {content}
        </WarningGate>
      ) : (
        content
      )}
    </main>
  );
}

async function ResultBody({
  meme,
  others,
  sort,
  page,
  notice,
}: {
  meme: Meme;
  others: Meme[];
  sort: OpinionSort;
  /** 0부터 */
  page: number;
  /** 찾던 문서가 아닌 다른 문서를 보일 때의 안내 */
  notice: string | null;
}) {
  let opinions = await fetchOpinions(meme.id, sort, page);
  // 주소창에서 마지막보다 뒤 페이지를 열었거나 그사이 의견이 줄었으면 마지막 페이지를 보인다
  if (opinions.content.length === 0 && opinions.totalPages > 0) {
    opinions = await fetchOpinions(meme.id, sort, opinions.totalPages - 1);
  }

  return (
    <>
      {notice && <p className={`notice ${styles.notice}`}>{notice}</p>}
      <div className={styles.layout}>
        <div className={styles.source}>
          <SourceCard meme={meme} />
          <OtherSources memes={others} />
        </div>

        <section className={styles.opinions}>
          <header className="section-head">
            <h2 className="section-title">
              의견
              <span className="section-count">
                <b className="text-violet num">{opinions.totalElements}</b>개
              </span>
            </h2>
            <div className="segmented" role="group" aria-label="정렬">
              {OPINION_SORTS.map(({ slug, label }) => (
                <Link
                  key={slug}
                  href={lookupHref(meme.word, { meme: meme.id, sort: slug })}
                  className="segment"
                  aria-current={slug === sort ? "true" : undefined}
                  scroll={false}
                >
                  {label}
                </Link>
              ))}
            </div>
          </header>

          {opinions.content.length === 0 ? (
            <p className="empty">아직 등록된 의견이 없어요.</p>
          ) : (
            <div className={styles.opinionList}>
              {opinions.content.map((opinion) => (
                <OpinionCard
                  key={opinion.id}
                  opinion={opinion}
                  detailHref={opinionHref(meme.word, opinion.id, { sort, page: toUiPage(opinions.page) })}
                />
              ))}
            </div>
          )}

          {opinions.totalPages > 1 && (
            <Pagination
              currentPage={toUiPage(opinions.page)}
              totalPages={opinions.totalPages}
              params={{ meme: String(meme.id) }}
            />
          )}
        </section>
      </div>
    </>
  );
}

function WordHeading({ word }: { word: string }) {
  return (
    <>
      <nav className="breadcrumb" aria-label="경로">
        <Link href="/lookup">밈 검색</Link>
        <span aria-current="page">{word}</span>
      </nav>
      <h1 className={styles.word}>{word}</h1>
    </>
  );
}

// TODO(lookup): 의견 쓰기를 연결하면 "첫 의견 남기기" 버튼을 넣는다(첫 의견을 쓰면 문서도 함께 만들어진다).
function NoResult({ word, title }: { word: string; title: string }) {
  return (
    <main className="page container">
      <WordHeading word={word} />
      <div className="empty">
        <p className="empty-title">{title}</p>
        <p>띄어쓰기나 철자를 바꿔 다시 찾아보세요.</p>
        <Link href="/lookup?mode=manual" className="btn btn-primary">
          다른 단어 검색하기
        </Link>
      </div>
    </main>
  );
}

function fetchOpinions(memeId: number, sort: OpinionSort, page: number) {
  const query = new URLSearchParams({ sort, page: String(page), size: String(OPINION_PAGE_SIZE) });
  return serverFetch<PageResponse<MemeOpinion>>(`/api/lookup/memes/${memeId}/interpretations?${query}`);
}

/** ?meme=의 문서. 없거나 숨겼거나 다른 단어의 문서면 null */
async function findById(id: string | undefined, memes: Meme[]): Promise<Meme | null> {
  if (!id || !/^\d+$/.test(id)) {
    return null;
  }
  const listed = memes.find((meme) => String(meme.id) === id);
  if (listed) {
    return listed;
  }
  const meme = await orNull(serverFetch<Meme>(`/api/lookup/memes/${id}`));
  return meme?.word === memes[0].word ? meme : null;
}

/** 그 단어·출처의 문서. 없거나 주소로 읽을 수 없으면 null */
async function findBySource(word: string, sourceUrl: string): Promise<Meme | null> {
  // 메인 화면의 링크 검색은 youtube.com/...처럼 https:// 없이도 넣을 수 있다
  const url = /^https?:\/\//i.test(sourceUrl) ? sourceUrl : `https://${sourceUrl}`;
  const found = await orNull(
    serverFetch<PageResponse<Meme>>(`/api/lookup/memes?${new URLSearchParams({ q: word, sourceUrl: url })}`),
  );
  return found?.content[0] ?? null;
}

/** 잘못된 값(400)이거나 없으면(404) null. 다른 오류는 그대로 던진다 */
async function orNull<T>(request: Promise<T>): Promise<T | null> {
  try {
    return await request;
  } catch (error) {
    if (error instanceof ApiError && (error.status === 400 || error.status === 404)) {
      return null;
    }
    throw error;
  }
}
