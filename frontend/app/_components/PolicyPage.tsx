import Link from "next/link";
import styles from "@/app/_components/PolicyPage.module.css";
import { POLICY_DOCUMENTS, type PolicyDocument } from "@/lib/policies";

// 정책 화면(/terms, /privacy-policy, /policy, #213)의 공통 틀. 기본 모양(--color-*)이다.
// 위에 다른 정책으로 가는 탭을 두어, 푸터에서 하나를 열어도 나머지를 바로 볼 수 있게 한다.
// 내용은 팀 확인 전까지 "준비 중"만 보인다(#253). 다시 보이려면 요약(document.summary)과 PolicyBody로 document를 그리면 된다.
export default function PolicyPage({ document }: { document: PolicyDocument }) {
  return (
    <main className={`container-narrow ${styles.page}`}>
      <nav aria-label="경로" className="breadcrumb">
        <Link href="/">홈</Link>
        <span aria-current="page">{document.title}</span>
      </nav>

      <nav aria-label="정책 문서" className={styles.tabs}>
        {POLICY_DOCUMENTS.map((item) => (
          <Link
            key={item.slug}
            href={item.href}
            aria-current={item.slug === document.slug ? "page" : undefined}
            className={styles.tab}
          >
            {item.title}
          </Link>
        ))}
      </nav>

      <header className="page-head">
        <div>
          <h1 className="page-title">{document.title}</h1>
          <p className="page-desc">내용을 준비 중입니다.</p>
        </div>
      </header>
    </main>
  );
}
