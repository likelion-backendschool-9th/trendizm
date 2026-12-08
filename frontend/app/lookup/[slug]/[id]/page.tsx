import type { Metadata } from "next";
import Link from "next/link";
import { notFound } from "next/navigation";
import { Suspense } from "react";
import styles from "@/app/lookup/[slug]/page.module.css";
import OpinionCard from "@/app/lookup/_components/OpinionCard";
import SourceCard from "@/app/lookup/_components/SourceCard";
import WarningGate from "@/app/lookup/_components/WarningGate";
import { wordFromSlug } from "@/app/lookup/_lib/metadata";
import { readListPosition } from "@/app/lookup/_lib/searchParams";
import type { Meme, MemeOpinion } from "@/app/lookup/_lib/types";
import Icon from "@/components/Icon";
import RefreshAfterReissue from "@/components/RefreshAfterReissue";
import { fetchSaved } from "@/lib/api/saveStatus";
import { ApiError, toUiPage } from "@/lib/api/types";
import { fetchAsViewer, renderedAsGuest } from "@/lib/api/viewer";
import { lookupHref } from "@/lib/lookupLinks";

// 의견 상세. 와이어프레임에 프레임이 없어 밈 검색 - 결과의 의견 카드 한 장을 옮겼다.
// 단어 제목과 "목록으로"의 모양은 결과 화면(../page.module.css)과 같이 쓴다.
// 의견은 id로만 찾는다. 주소의 단어는 보기 좋으라고 있는 값이라, 화면에는 문서의 단어를 쓴다.
// ?sort=, ?page=는 목록에서 보던 자리다. "목록으로"가 그 자리로 돌아간다.

export async function generateMetadata({ params }: PageProps<"/lookup/[slug]/[id]">): Promise<Metadata> {
  const word = wordFromSlug((await params).slug);
  return { title: word ? `"${word}" 의견 · 밈 검색` : "밈 검색" };
}

export default function OpinionDetailPage({ params, searchParams }: PageProps<"/lookup/[slug]/[id]">) {
  return (
    <Suspense fallback={<p className="empty">불러오는 중...</p>}>
      <OpinionDetail params={params} searchParams={searchParams} />
    </Suspense>
  );
}

async function OpinionDetail({ params, searchParams }: PageProps<"/lookup/[slug]/[id]">) {
  const [{ id }, query] = await Promise.all([params, searchParams]);
  if (!/^\d+$/.test(id)) {
    notFound();
  }
  const [{ opinion, meme, saved }, asGuest] = await Promise.all([fetchOpinion(id), renderedAsGuest()]);
  const { sort, page } = readListPosition(query);
  const listHref = lookupHref(meme.word, { meme: meme.id, sort, page: toUiPage(page) });

  // 결과 화면과 같은 배치: 왼쪽에 콘텐츠 정보, 오른쪽에 의견
  const content = (
    <div className={styles.layout}>
      <div className={styles.source}>
        <SourceCard meme={meme} saved={saved} />
      </div>
      <div className={styles.opinions}>
        <OpinionCard opinion={opinion} asGuest={asGuest} listHref={listHref} />
        <div className={styles.back}>
          <Link href={listHref} className="btn btn-secondary">
            <Icon name="list" size={16} /> 목록으로
          </Link>
        </div>
      </div>
    </div>
  );

  return (
    <main className="page container">
      {/* 액세스 토큰 없이 그렸으면, 브라우저에서 로그인을 확인한 뒤 로그인 상태면 내 투표까지 보이게 다시 그린다 */}
      {asGuest && <RefreshAfterReissue />}
      <nav className="breadcrumb" aria-label="경로">
        <Link href="/lookup">밈 검색</Link>
        <Link href={listHref}>{meme.word}</Link>
        <span aria-current="page">의견</span>
      </nav>
      <h1 className={styles.word}>{meme.word}</h1>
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

/**
 * 의견과 그 문서, 문서 저장 여부. 없거나 숨겼으면 404 화면.
 * 저장 여부는 문서 id만 있으면 되므로 문서와 함께 부른다(받지 못하면 false, lib/api/saveStatus.ts)
 */
async function fetchOpinion(id: string): Promise<{ opinion: MemeOpinion; meme: Meme; saved: boolean }> {
  try {
    const opinion = await fetchAsViewer<MemeOpinion>(`/api/lookup/interpretations/${id}`);
    const [meme, saved] = await Promise.all([
      fetchAsViewer<Meme>(`/api/lookup/memes/${opinion.memeId}`),
      fetchSaved(`/api/lookup/memes/${opinion.memeId}/saved`),
    ]);
    return { opinion, meme, saved };
  } catch (error) {
    // 400은 id가 백엔드가 받을 수 없을 만큼 큰 숫자일 때
    if (error instanceof ApiError && (error.status === 404 || error.status === 400)) {
      notFound();
    }
    throw error;
  }
}
