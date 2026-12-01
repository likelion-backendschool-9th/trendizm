import Link from "next/link";
import { Suspense } from "react";
import styles from "@/app/lookup/[slug]/page.module.css";
import OpinionCard, { type Opinion } from "@/app/lookup/_components/OpinionCard";
import SourceCard from "@/app/lookup/_components/SourceCard";
import Pagination from "@/components/Pagination";

// 와이어프레임: 밈 검색 - 결과
// 넓은 화면: 왼쪽에 단어가 나온 콘텐츠 정보(썸네일 위, 설명 아래), 오른쪽에 사람들이 남긴 의견(뜻) 카드.
// 좁은 화면: 콘텐츠 정보 → 의견 순서로 한 줄로 쌓는다.
// 와이어프레임에 없던 것: 경로(밈 검색 / 단어)와 큰 단어 제목.

const OPINION_COUNT = 10;

const OPINIONS: Opinion[] = [
  {
    id: 1,
    meaning: "A라는 뜻",
    author: "아무개1",
    agreeCount: 12,
    description:
      "A라는 뜻에 대한 설명이고 B라는 내용이 있으며 C를 통해 화제가 되었다.",
    examples: ["아 역시 ‘A’하죠~", "역시 ‘A’보단 ‘A’지~"],
    comments: [
      {
        id: 1,
        author: "댓글작성자 A",
        body: "댓글입니다 댓글입니다",
        createdAt: "2026-01-01 14:00:00",
        likeCount: 100,
        replies: [
          {
            id: 2,
            author: "댓글작성자 AB",
            body: "댓글입니다 댓글입니다",
            createdAt: "2026-01-01 14:00:00",
            likeCount: 80,
          },
        ],
      },
    ],
  },
  {
    id: 2,
    meaning: "B가 A해서 C라는 뜻",
    author: "아무개2",
    agreeCount: 5,
    description:
      "B가 A해서 C라는 뜻, 이것에 대한 어원은 ○○라는 커뮤니티에서 시작되었다.",
    examples: ["“000?” “000!”", "000급이네"],
    comments: [],
  },
];

export default function LookupResultPage({
  params,
}: PageProps<"/lookup/[slug]">) {
  return (
    <Suspense fallback={<p className="empty">불러오는 중...</p>}>
      <LookupResult params={params} />
    </Suspense>
  );
}

async function LookupResult({
  params,
}: Pick<PageProps<"/lookup/[slug]">, "params">) {
  const { slug } = await params;
  // params에는 인코딩된 값이 그대로 들어온다.
  const word = decodeURIComponent(slug);

  return (
    <main className="page container">
      <nav className="breadcrumb" aria-label="경로">
        <Link href="/lookup">밈 검색</Link>
        <span aria-current="page">{word}</span>
      </nav>
      <h1 className={styles.word}>{word}</h1>

      <div className={styles.layout}>
        <SourceCard word={word} className={styles.source} />

        <section className={styles.opinions}>
          <header className="section-head">
            <h2 className="section-title">
              의견
              <span className="section-count">
                <b className="text-violet num">{OPINION_COUNT}</b>개
              </span>
            </h2>
            {/* TODO: 정렬 연결 */}
            <div className="segmented" role="group" aria-label="정렬">
              {["신뢰도순", "최신순"].map((sort, index) => (
                <button key={sort} type="button" className="segment" aria-pressed={index === 0}>
                  {sort}
                </button>
              ))}
            </div>
          </header>

          <div className={styles.opinionList}>
            {OPINIONS.map((opinion) => (
              <OpinionCard key={opinion.id} opinion={opinion} detailHref={`/lookup/${slug}/${opinion.id}`} />
            ))}
          </div>

          {/* TODO: 실제 현재 페이지와 전체 페이지 수 연결 */}
          <Pagination currentPage={1} totalPages={10} />
        </section>
      </div>
    </main>
  );
}
