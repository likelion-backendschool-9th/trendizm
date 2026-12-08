import type { Metadata } from "next";
import Link from "next/link";
import { Suspense } from "react";
import styles from "@/app/lookup/[slug]/page.module.css";
import ClearSearchMark from "@/app/lookup/_components/ClearSearchMark";
import OpinionCard from "@/app/lookup/_components/OpinionCard";
import OtherSources from "@/app/lookup/_components/OtherSources";
import SourceCard from "@/app/lookup/_components/SourceCard";
import WarningGate from "@/app/lookup/_components/WarningGate";
import { wordFromSlug } from "@/app/lookup/_lib/metadata";
import { first, readListPosition } from "@/app/lookup/_lib/searchParams";
import { OPINION_SORTS, type Meme, type MemeOpinion } from "@/app/lookup/_lib/types";
import Pagination from "@/components/Pagination";
import RefreshAfterReissue from "@/components/RefreshAfterReissue";
import { fetchSaved } from "@/lib/api/saveStatus";
import { ApiError, toUiPage, type PageResponse } from "@/lib/api/types";
import { fetchAsViewer, renderedAsGuest } from "@/lib/api/viewer";
import { lookupHref, newOpinionHref, opinionHref, withHttps, type OpinionSort } from "@/lib/lookupLinks";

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
//
// 검색창에서 온 검색(?from=search)이면 문서 목록 요청에 from=search와 사용자 IP를 함께 보내 인기 검색어에 센다(#194).
// 백엔드는 결과가 1건 이상일 때만 센다. 고른 뒤의 링크에는 from을 붙이지 않고, 화면을 그린 뒤 주소에서도 지운다(ClearSearchMark).
// 그래서 재발급 뒤 다시 그리기·새로고침·공유 링크는 다시 세지 않는다.

const OPINION_PAGE_SIZE = 10;
/** 한 번에 불러오는 같은 단어의 문서 수 */
const MEME_SIZE = 20;

export async function generateMetadata({ params }: PageProps<"/lookup/[slug]">): Promise<Metadata> {
  const word = wordFromSlug((await params).slug);
  return { title: word ? `"${word}" 뜻 · 밈 검색` : "밈 검색" };
}

export default function LookupResultPage({ params, searchParams }: PageProps<"/lookup/[slug]">) {
  return (
    <Suspense fallback={<p className="empty">불러오는 중...</p>}>
      {/* 센 뒤 주소에서 from=search를 지운다. 문서가 없을 때(일찍 끝나는 화면)에도 지우도록 결과 바깥에 둔다 */}
      <ClearSearchMark />
      <LookupResult params={params} searchParams={searchParams} />
    </Suspense>
  );
}

async function LookupResult({ params, searchParams }: PageProps<"/lookup/[slug]">) {
  const [{ slug }, query] = await Promise.all([params, searchParams]);
  // params에는 인코딩된 값이 그대로 들어온다.
  const word = decodeURIComponent(slug);
  const sourceUrl = first(query.url)?.trim();
  // 사이트 주소와 함께 찾는 검색은 세지 않는다(이 화면은 목록 요청에 주소를 넘기지 않아 백엔드가 구별하지 못한다)
  const fromSearch = first(query.from) === "search" && !sourceUrl;

  let memes: Meme[];
  try {
    const memeQuery = new URLSearchParams({ q: word, size: String(MEME_SIZE) });
    if (fromSearch) {
      memeQuery.set("from", "search");
    }
    memes = (await fetchAsViewer<PageResponse<Meme>>(`/api/lookup/memes?${memeQuery}`, { withClientIp: fromSearch })).content;
  } catch (error) {
    // 너무 길거나 쓸 수 없는 문자가 든 단어
    if (error instanceof ApiError && error.status === 400) {
      return <NoResult word={word} title="검색할 수 없는 단어예요" />;
    }
    throw error;
  }
  if (memes.length === 0) {
    return <NoResult word={word} title="아직 등록된 문서가 없어요" writeHref={newOpinionHref(word, { url: sourceUrl })} />;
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
      // 그 출처의 문서가 없을 때만, 찾던 주소를 의견 쓰기에 채워 준다
      newSourceUrl={!picked && !bySource ? sourceUrl : undefined}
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
  newSourceUrl,
}: {
  meme: Meme;
  others: Meme[];
  sort: OpinionSort;
  /** 0부터 */
  page: number;
  /** 찾던 문서가 아닌 다른 문서를 보일 때의 안내 */
  notice: string | null;
  /** "다른 출처로 의견 쓰기"에 미리 채울 주소 */
  newSourceUrl?: string;
}) {
  // 저장 여부와 의견 목록은 서로 기다리지 않게 함께 부른다
  const [asGuest, saved, firstOpinions] = await Promise.all([
    renderedAsGuest(),
    fetchSaved(`/api/lookup/memes/${meme.id}/saved`),
    fetchOpinions(meme.id, sort, page),
  ]);
  let opinions = firstOpinions;
  // 주소창에서 마지막보다 뒤 페이지를 열었거나 그사이 의견이 줄었으면 마지막 페이지를 보인다
  if (opinions.content.length === 0 && opinions.totalPages > 0) {
    opinions = await fetchOpinions(meme.id, sort, opinions.totalPages - 1);
  }

  return (
    <>
      {/* 액세스 토큰 없이 그렸으면, 브라우저에서 로그인을 확인한 뒤 로그인 상태면 내 투표까지 보이게 다시 그린다 */}
      {asGuest && <RefreshAfterReissue />}
      {notice && <p className={`notice ${styles.notice}`}>{notice}</p>}
      <div className={styles.layout}>
        <div className={styles.source}>
          <SourceCard meme={meme} saved={saved} />
          {/* 로그인이 필요한 화면이라 미리 불러오지 않는다(누를 때 proxy.ts가 로그인을 확인하게) */}
          <div className={styles.write}>
            <Link href={newOpinionHref(meme.word, { meme: meme.id })} prefetch={false} className="btn btn-primary btn-sm">
              의견 쓰기
            </Link>
            <Link href={newOpinionHref(meme.word, { url: newSourceUrl })} prefetch={false} className="btn btn-secondary btn-sm">
              다른 출처로 의견 쓰기
            </Link>
          </div>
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
                  asGuest={asGuest}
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

function NoResult({
  word,
  title,
  writeHref,
}: {
  word: string;
  title: string;
  /** 주면 "첫 의견 남기기"를 보인다. 첫 의견을 쓰면 문서도 함께 만들어진다 */
  writeHref?: string;
}) {
  return (
    <main className="page container">
      <WordHeading word={word} />
      <div className="empty">
        <p className="empty-title">{title}</p>
        <p>띄어쓰기나 철자를 바꿔 다시 찾아보세요.</p>
        <div className={styles.emptyActions}>
          <Link href="/lookup?mode=manual" className={`btn ${writeHref ? "btn-secondary" : "btn-primary"}`}>
            다른 단어 검색하기
          </Link>
          {writeHref && (
            <Link href={writeHref} prefetch={false} className="btn btn-primary">
              첫 의견 남기기
            </Link>
          )}
        </div>
      </div>
    </main>
  );
}

function fetchOpinions(memeId: number, sort: OpinionSort, page: number) {
  const query = new URLSearchParams({ sort, page: String(page), size: String(OPINION_PAGE_SIZE) });
  return fetchAsViewer<PageResponse<MemeOpinion>>(`/api/lookup/memes/${memeId}/interpretations?${query}`);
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
  const meme = await orNull(fetchAsViewer<Meme>(`/api/lookup/memes/${id}`));
  return meme?.word === memes[0].word ? meme : null;
}

/** 그 단어·출처의 문서. 없거나 주소로 읽을 수 없으면 null */
async function findBySource(word: string, sourceUrl: string): Promise<Meme | null> {
  // 메인 화면의 링크 검색은 youtube.com/...처럼 https:// 없이도 넣을 수 있다
  const found = await orNull(
    fetchAsViewer<PageResponse<Meme>>(`/api/lookup/memes?${new URLSearchParams({ q: word, sourceUrl: withHttps(sourceUrl) })}`),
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
