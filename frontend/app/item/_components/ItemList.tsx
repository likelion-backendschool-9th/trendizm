import Link from "next/link";
import CategoryNav from "@/app/item/_components/CategoryNav";
import styles from "@/app/item/_components/ItemList.module.css";
import RecommendationCarousel from "@/app/item/_components/RecommendationCarousel";
import SortSelect from "@/app/item/_components/SortSelect";
import { answerLabel, answerTagClass, formatDate } from "@/app/item/_lib/format";
import type { ItemQuestionSort, ItemQuestionSummary } from "@/app/item/_lib/types";
import Icon from "@/components/Icon";
import Pagination from "@/components/Pagination";
import { toUiPage, type PageResponse } from "@/lib/api/types";

type ItemListProps = {
  cate?: string;
  subcate?: string;
  sort: ItemQuestionSort;
  questions: PageResponse<ItemQuestionSummary>;
};

// 와이어프레임: 트렌드 아이템 (item) - 수정본. 질문마다 왼쪽 글 + 오른쪽 추천 아이템 미리보기로 놓는다.
// 질문은 하나씩 테두리 상자로 나누고, 목록 위 도구 줄에는 개수와 정렬을 둔다.
// /item, /item/cate/[cate], /item/cate/[cate]/[subcate]가 함께 쓴다.
// 오른쪽 칸: 추천 아이템이 있으면 "추천해요" 많은 순 최대 5개를 캐러셀로(항상 잠긴 미리보기), 없으면 추천하러 가기 링크.
// 아이템 내용은 상세에서 100P로 연다.
// TODO(item): '답변 대기중만 보기'는 목록 API에 조건이 생기면 넣는다.
export default function ItemList({ cate, subcate, sort, questions }: ItemListProps) {
  const basePath = cate && subcate ? `/item/cate/${cate}/${subcate}` : cate ? `/item/cate/${cate}` : "/item";

  return (
    <main className="b-page b-page-wide">
      <div className={`b-wrap b-wrap-list ${styles.wrap}`}>
        <header className="b-toolbar">
          <div>
            <h1 className="b-h-page b-h-page-lg">트렌드 아이템</h1>
          </div>
          <Link href="/item/new"
            // 로그인이 필요한 화면이라 미리 불러오지 않는다(누를 때 proxy.ts가 로그인을 확인하게)
            prefetch={false}
            className="b-btn b-btn-pri">
            <Icon name="plus" size={16} />
            질문하기
          </Link>
        </header>

        <CategoryNav cate={cate} subcate={subcate} sort={sort} />

        {/* 목록 위 도구 줄: 왼쪽에 개수, 오른쪽 끝에 정렬 */}
        <div className={styles.toolbar}>
          <p className={styles.count}>
            질문 <b className="num">{questions.totalElements}</b>개
          </p>
          <SortSelect basePath={basePath} sort={sort} />
        </div>

        {questions.content.length === 0 ? (
          <div className="b-empty">
            <span className="b-empty-em" aria-hidden="true">
              <Icon name="item" />
            </span>
            <b>아직 질문이 없어요</b>
            <p>첫 질문을 올려 보세요.</p>
            <Link
              href="/item/new"
              // 로그인이 필요한 화면이라 미리 불러오지 않는다(누를 때 proxy.ts가 로그인을 확인하게)
              prefetch={false}
              className="b-btn b-btn-sec b-btn-sm"
            >
              질문하기
            </Link>
          </div>
        ) : (
          <section aria-label="질문 목록" className={styles.list}>
            {questions.content.map((question) => (
              <article key={question.id} className={styles.iq}>
                <div className={styles.main}>
                  <div className={styles.tags}>
                    <span className="b-tag">{question.subcategory.label}</span>
                    {/* 해결됨은 민트, 답변 대기중은 보라 */}
                    <span className={answerTagClass(question.recommendationCount, question.solved)}>
                      {answerLabel(question.recommendationCount, question.solved)}
                    </span>
                  </div>
                  <h2 className={styles.title}>
                    <Link href={`/item/${question.id}`} className={styles.titleLink}>
                      {question.title}
                    </Link>
                  </h2>
                  <p className={styles.preview}>{question.contentPreview}</p>
                  <p className={`b-meta ${styles.meta}`}>
                    <span>{question.authorNickname}</span>
                    <span className="b-dot" aria-hidden="true" />
                    <span className="num">{formatDate(question.createdAt)}</span>
                    <span className="b-dot" aria-hidden="true" />
                    <span>댓글 {question.commentCount}</span>
                    <span className="b-dot" aria-hidden="true" />
                    <span>조회 {question.viewCount}</span>
                  </p>
                </div>

                {question.topRecommendations.length > 0 ? (
                  <RecommendationCarousel
                    questionId={question.id}
                    questionTitle={question.title}
                    previews={question.topRecommendations}
                  />
                ) : (
                  <div className={styles.side}>
                    <Link
                      href={`/item/${question.id}#recommendations`}
                      aria-label={`${question.title} 추천 아이템 보기`}
                      className={styles.lockb}
                    >
                      <Icon name="plus" size={18} />
                      아는 아이템 추천하기
                    </Link>
                    <p className={`${styles.sideRow} ${styles.sideRowCenter}`}>아직 추천이 없어요</p>
                  </div>
                )}
              </article>
            ))}
          </section>
        )}

        <Pagination variant="b" currentPage={toUiPage(questions.page)} totalPages={questions.totalPages} />
      </div>
    </main>
  );
}
