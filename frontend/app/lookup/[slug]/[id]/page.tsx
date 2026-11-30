import Link from "next/link";
import { Suspense } from "react";
import styles from "@/app/lookup/[slug]/page.module.css";
import OpinionCard, { type Opinion } from "@/app/lookup/_components/OpinionCard";
import SourceCard from "@/app/lookup/_components/SourceCard";
import Icon from "@/components/Icon";

// 의견 상세. 와이어프레임에 프레임이 없어 밈 검색 - 결과의 의견 카드 한 장을 옮겼다.
// 단어 제목과 "목록으로"의 모양은 결과 화면(../page.module.css)과 같이 쓴다.

const OPINION: Opinion = {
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
};

export default function OpinionDetailPage({
  params,
}: PageProps<"/lookup/[slug]/[id]">) {
  return (
    <Suspense fallback={<p className="empty">불러오는 중...</p>}>
      <OpinionDetail params={params} />
    </Suspense>
  );
}

async function OpinionDetail({
  params,
}: Pick<PageProps<"/lookup/[slug]/[id]">, "params">) {
  const { slug } = await params;

  // params에는 인코딩된 값이 그대로 들어온다.
  const word = decodeURIComponent(slug);

  return (
    <main className="page container">
      <nav className="breadcrumb" aria-label="경로">
        <Link href="/lookup">밈 검색</Link>
        <Link href={`/lookup/${slug}`}>{word}</Link>
        <span aria-current="page">의견</span>
      </nav>
      <h1 className={styles.word}>{word}</h1>
      {/* 결과 화면과 같은 배치: 왼쪽에 콘텐츠 정보, 오른쪽에 의견 */}
      <div className={styles.layout}>
        <SourceCard word={word} className={styles.source} />
        <div className={styles.opinions}>
          <OpinionCard opinion={OPINION} />
          <div className={styles.back}>
            <Link href={`/lookup/${slug}`} className="btn btn-secondary">
              <Icon name="list" size={16} /> 목록으로
            </Link>
          </div>
        </div>
      </div>
    </main>
  );
}
