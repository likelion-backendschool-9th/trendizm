import type { Metadata } from "next";
import Link from "next/link";
import { notFound } from "next/navigation";
import { Suspense } from "react";
import OpinionWriteForm from "@/app/lookup/[slug]/new/_components/OpinionWriteForm";
import styles from "@/app/lookup/[slug]/page.module.css";
import { wordFromSlug } from "@/app/lookup/_lib/metadata";
import { first } from "@/app/lookup/_lib/searchParams";
import type { Meme } from "@/app/lookup/_lib/types";
import { serverFetch } from "@/lib/api/server";
import { ApiError } from "@/lib/api/types";
import { lookupHref } from "@/lib/lookupLinks";

// 의견 쓰기. 로그인이 필요하다(proxy.ts).
// 주소가 /lookup/new가 아닌 까닭: "new"라는 단어의 검색 결과 화면(/lookup/new)을 가리게 된다.
// - ?meme=3: 있는 문서에 쓴다(결과 화면의 "의견 쓰기").
// - 없으면 출처를 함께 받는다. 그 단어·출처의 문서가 없으면 의견과 함께 만들어진다("첫 의견 남기기", "다른 출처로 의견 쓰기").
//   ?url=은 사이트 주소와 함께 검색했을 때 미리 채울 주소다.

export async function generateMetadata({ params }: PageProps<"/lookup/[slug]/new">): Promise<Metadata> {
  const word = wordFromSlug((await params).slug);
  return { title: word ? `"${word}" 의견 쓰기 · 밈 검색` : "의견 쓰기 · 밈 검색" };
}

export default function NewOpinionPage({ params, searchParams }: PageProps<"/lookup/[slug]/new">) {
  return (
    <Suspense fallback={<p className="empty">불러오는 중...</p>}>
      <NewOpinion params={params} searchParams={searchParams} />
    </Suspense>
  );
}

async function NewOpinion({ params, searchParams }: PageProps<"/lookup/[slug]/new">) {
  const [{ slug }, query] = await Promise.all([params, searchParams]);
  const memeId = first(query.meme);
  const meme = memeId === undefined ? null : await fetchMeme(memeId);
  // params에는 인코딩된 값이 그대로 들어온다.
  const word = meme?.word ?? decodeURIComponent(slug);
  const sourceUrl = first(query.url) ?? "";
  const backHref = lookupHref(word, meme ? { meme: meme.id } : { url: sourceUrl });

  return (
    <main className="page container">
      <nav className="breadcrumb" aria-label="경로">
        <Link href="/lookup">밈 검색</Link>
        <Link href={backHref}>{word}</Link>
        <span aria-current="page">의견 쓰기</span>
      </nav>
      <h1 className={styles.word}>{word}</h1>
      <OpinionWriteForm
        // 다른 단어나 출처로 다시 들어오면 새 폼으로 시작한다
        key={`${word} ${meme?.id ?? ""} ${sourceUrl}`}
        word={word}
        meme={meme}
        initialSourceUrl={sourceUrl}
        backHref={backHref}
      />
    </main>
  );
}

/** 없거나 숨긴 문서면 404 화면 */
async function fetchMeme(id: string): Promise<Meme> {
  if (!/^\d+$/.test(id)) {
    notFound();
  }
  try {
    return await serverFetch<Meme>(`/api/lookup/memes/${id}`);
  } catch (error) {
    // 400은 id가 백엔드가 받을 수 없을 만큼 큰 숫자일 때
    if (error instanceof ApiError && (error.status === 404 || error.status === 400)) {
      notFound();
    }
    throw error;
  }
}
