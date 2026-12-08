import Link from "next/link";
import { unstable_rethrow } from "next/navigation";
import { answerLabel } from "@/app/item/_lib/format";
import type { ItemQuestionSummary } from "@/app/item/_lib/types";
import styles from "@/app/page.module.css";
import Icon from "@/components/Icon";
import { serverFetch } from "@/lib/api/server";
import type { PageResponse } from "@/lib/api/types";

// 메인페이지의 트렌드 아이템. 최근 질문 3개를 줄 목록으로 보여 준다.
// serverFetch를 부르므로 app/page.tsx에서 <Suspense>로 감싼다.
// 목록 응답의 추천 아이템은 늘 잠긴 미리보기라 사진·가격이 없다. 그래서 상품 사진 자리는 아이콘으로,
// 가격 줄은 "잠금 · 100P로 보기"(추천이 있을 때) 또는 추천을 기다린다는 안내로 채운다.

const SIZE = 3;

export default async function HomeItems() {
  let questions: ItemQuestionSummary[];
  try {
    const page = await serverFetch<PageResponse<ItemQuestionSummary>>(`/api/items?page=0&size=${SIZE}`);
    questions = page.content;
  } catch (error) {
    // Next 내부 오류(미리 그리기 중단, notFound·redirect 등)는 삼키지 않고 다시 던진다(#176)
    unstable_rethrow(error);
    // 메인페이지는 한 구역이 실패해도 나머지를 보여 준다
    return <p className={`b-empty ${styles.blockEmpty}`}>질문을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.</p>;
  }
  if (questions.length === 0) {
    return <p className={`b-empty ${styles.blockEmpty}`}>아직 올라온 질문이 없어요.</p>;
  }

  return (
    <ul>
      {questions.map((question) => (
        <li key={question.id}>
          <Link href={`/item/${question.id}`} className={styles.qa}>
            <span className={`b-thumb b-thumb-sq ${styles.qaThumb}`}>
              <Icon name="item" size={22} />
            </span>
            <div className={styles.qaBody}>
              <h3 className={styles.rowTitle}>{question.title}</h3>
              <div className={`b-meta ${styles.qaMeta}`}>
                <span>{question.subcategory.label}</span>
                <span className="b-dot" />
                <span className="num">{answerLabel(question.recommendationCount, question.solved)}</span>
                <span className="b-dot" />
                <span className="num">댓글 {question.commentCount}</span>
              </div>
              <p className={styles.qaPrice}>
                {question.recommendationCount > 0 ? (
                  <span className={`b-mut ${styles.locked}`}>
                    <Icon name="lock" size={16} />
                    잠금 · 100P로 보기
                  </span>
                ) : (
                  <span className="b-mut">{question.solved ? "해결된 질문이에요" : "첫 추천을 기다리고 있어요"}</span>
                )}
              </p>
            </div>
          </Link>
        </li>
      ))}
    </ul>
  );
}

/** 불러오는 동안 같은 높이로 자리를 잡아 둔다 */
export function HomeItemsSkeleton() {
  return (
    <div aria-hidden="true" className={styles.rowSkeletons}>
      {Array.from({ length: SIZE }, (_, index) => (
        <span key={index} className={`b-skel ${styles.qaSkeleton}`} />
      ))}
    </div>
  );
}
