import type { Metadata } from "next";
import Link from "next/link";
import QuestionForm from "@/app/item/new/_components/QuestionForm";
import styles from "@/app/item/new/page.module.css";

export const metadata: Metadata = {
  title: "질문하기 · 트렌드 아이템",
};

// 트렌드 아이템 질문하기. 로그인하지 않았으면 폼이 로그인 화면으로 보낸다.
// /item/[id]보다 이 고정 경로가 먼저 맞는다.
export default function NewItemQuestionPage() {
  return (
    <main className="b-page b-page-wide">
      <div className={`b-wrap ${styles.wrap}`}>
        <nav aria-label="경로" className="b-crumb">
          <Link href="/item">트렌드 아이템</Link>
          <span aria-hidden="true">›</span>
          <span aria-current="page">질문하기</span>
        </nav>
        <div>
          <h1 className="b-h-page b-h-page-lg">어떤 아이템을 찾고 있나요?</h1>
          <p className={`b-sub ${styles.desc}`}>조건을 자세히 적을수록 딱 맞는 추천을 받을 수 있어요.</p>
        </div>
        <QuestionForm />
      </div>
    </main>
  );
}
