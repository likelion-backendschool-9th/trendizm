import type { Metadata } from "next";
import Link from "next/link";
import { notFound, unstable_rethrow } from "next/navigation";
import { cache, Suspense } from "react";
import Comments from "@/app/item/[id]/_components/Comments";
import Recommendations from "@/app/item/[id]/_components/Recommendations";
import BlockButton from "@/app/item/[id]/_components/BlockButton";
import BlockedQuestion from "@/app/item/[id]/_components/BlockedQuestion";
import QuestionLikeButton from "@/app/item/[id]/_components/QuestionLikeButton";
import ShareButton from "@/app/item/[id]/_components/ShareButton";
import SolveButton from "@/app/item/[id]/_components/SolveButton";
import styles from "@/app/item/[id]/page.module.css";
import ItemLoading from "@/app/item/_components/ItemLoading";
import { findCategory } from "@/app/item/_lib/categories";
import { answerLabel, answerTagClass, formatDate } from "@/app/item/_lib/format";
import type {
  ItemAdjacentQuestions,
  ItemComment,
  ItemQuestion,
  ItemQuestionSummary,
  ItemRecommendation,
} from "@/app/item/_lib/types";
import ReportButton from "@/components/ReportButton";
import SaveButton from "@/components/SaveButton";
import Icon from "@/components/Icon";
import RefreshAfterReissue from "@/components/RefreshAfterReissue";
import { serverFetch } from "@/lib/api/server";
import { fetchSaved } from "@/lib/api/saveStatus";
import { ApiError, type PageResponse } from "@/lib/api/types";
import { fetchAsViewer, renderedAsGuest } from "@/lib/api/viewer";

// 와이어프레임: 트렌드 아이템 - 상세페이지 (item/[id]) - 수정본. 본문 + 오른쪽 보조 영역으로 놓는다.
// 질문 글, 추천 아이템(잠금 해제·등록), 댓글(작성·답글·공감), 같은 소분류의 다른 질문을 보여 준다.
// 조회수, 공유(링크 복사), 신고(모달), 이전/다음 글, 댓글 공감순 정렬을 함께 보여 준다.
// 저장 버튼은 공유·신고 옆에 둔다(#229).
// 해결 상태는 질문한 사람이 직접 표시하고 풀 수 있다(SolveButton).
// 차단은 트렌드 아이템 안에서만이다. 차단한 회원의 글은 목록에서 빠지고, 상세는 본문을 가린다(BlockedQuestion).

const COMMENT_PAGE_SIZE = 10;
const SIMILAR_SIZE = 5;

const DEFAULT_TITLE = "트렌드 아이템";

/**
 * 질문 글 상세. GET /api/items/{id}는 부를 때마다 조회수가 오른다(비로그인은 매번 센다).
 * 탭 제목(generateMetadata)과 화면이 한 요청 안에서 같은 결과를 쓰도록 React cache로 한 번만 부른다(#268).
 */
const getQuestion = cache((id: string) => fetchAsViewer<ItemQuestion>(`/api/items/${id}`));

/** 브라우저 탭 제목. 예: "오래 걸어도 편한 운동화 있을까요? · 트렌드 아이템". 없거나 받지 못하면 "트렌드 아이템"(화면이 404를 따로 보인다) */
export async function generateMetadata({ params }: PageProps<"/item/[id]">): Promise<Metadata> {
  const { id } = await params;
  if (!/^\d+$/.test(id)) {
    return { title: DEFAULT_TITLE };
  }
  try {
    const question = await getQuestion(id);
    return { title: `${question.title} · ${DEFAULT_TITLE}` };
  } catch (error) {
    // Next가 렌더링을 미루려고 던지는 신호는 삼키지 않고 다시 던진다
    unstable_rethrow(error);
    return { title: DEFAULT_TITLE };
  }
}

export default function ItemDetailPage({ params }: PageProps<"/item/[id]">) {
  return (
    <Suspense fallback={<ItemLoading variant="detail" />}>
      <ItemDetail params={params} />
    </Suspense>
  );
}

async function ItemDetail({ params }: Pick<PageProps<"/item/[id]">, "params">) {
  const { id } = await params;
  if (!/^\d+$/.test(id)) {
    notFound();
  }

  let question: ItemQuestion;
  try {
    question = await getQuestion(id);
  } catch (error) {
    if (error instanceof ApiError && error.status === 404) {
      notFound();
    }
    throw error;
  }

  const [recommendations, comments, similar, adjacent, saved, asGuest] = await Promise.all([
    fetchAsViewer<ItemRecommendation[]>(`/api/items/${id}/recommendations`),
    fetchAsViewer<PageResponse<ItemComment>>(
      `/api/items/${id}/comments?page=0&size=${COMMENT_PAGE_SIZE}`,
    ),
    // 로그인했으면 내가 차단한 회원의 글이 빠지도록 보는 사람 기준으로 부른다
    fetchAsViewer<PageResponse<ItemQuestionSummary>>(
      `/api/items?subcategory=${question.subcategory.slug}&size=${SIMILAR_SIZE + 1}`,
    ),
    serverFetch<ItemAdjacentQuestions>(`/api/items/${id}/adjacent`),
    fetchSaved(`/api/items/${id}/saved`),
    renderedAsGuest(),
  ]);
  // 질문자가 적은 찾는 조건만 보인다. 하나도 없으면 칸을 그리지 않는다
  const conditions = [
    { label: "스타일", value: question.conditions.style },
    { label: "색상", value: question.conditions.color },
    { label: "느낌", value: question.conditions.feel },
    { label: "재질", value: question.conditions.material },
  ].filter((condition): condition is { label: string; value: string } => condition.value !== null);
  const similarQuestions = similar.content
    .filter((other) => other.id !== question.id)
    .slice(0, SIMILAR_SIZE);
  const category = findCategory(question.category.slug);

  return (
    <main className="b-page b-page-wide">
      {/* 액세스 토큰 없이 그렸으면, 브라우저에서 로그인을 확인(필요하면 재발급)한 뒤 로그인 상태면 다시 그린다 */}
      {asGuest && <RefreshAfterReissue />}
      <div className={`b-wrap ${styles.wrap}`}>
        <div className="b-toolbar">
          <nav aria-label="경로" className="b-crumb">
            <Link href="/item">트렌드 아이템</Link>
            <span aria-hidden="true">›</span>
            <Link href={`/item/cate/${question.category.slug}`}>{question.category.label}</Link>
            <span aria-hidden="true">›</span>
            <Link href={`/item/cate/${question.category.slug}/${question.subcategory.slug}`} aria-current="page">
              {question.subcategory.label}
            </Link>
          </nav>
          <Link href="/item/new"
            // 로그인이 필요한 화면이라 미리 불러오지 않는다(누를 때 proxy.ts가 로그인을 확인하게)
            prefetch={false}
            className="b-btn b-btn-pri b-btn-sm">
            <Icon name="plus" size={16} />
            질문하기
          </Link>
        </div>
        <div className="b-split">
          <div className={styles.body}>
            <article className={styles.question}>
              <div className={styles.tags}>
                <span className="b-tag">{question.subcategory.label}</span>
                {/* 해결됨은 민트, 답변 대기중은 보라 */}
                <span className={answerTagClass(question.recommendationCount, question.solved)}>
                  {answerLabel(question.recommendationCount, question.solved)}
                </span>
              </div>
              <h1 className="b-h-page">{question.title}</h1>
              <div className={styles.author}>
                <span className="b-av b-av-sm" aria-hidden="true">
                  {question.authorNickname.slice(0, 1)}
                </span>
                <b>
                  {question.authorNickname}
                  {question.mine && " (나)"}
                </b>
                <span className="b-mut">
                  <span className="num">{formatDate(question.createdAt)}</span> · 조회 {question.viewCount}
                </span>
              </div>
              {/* 내가 차단한 회원의 글이면 본문을 가리고 "그래도 보기"를 둔다(목록에서는 이미 빠져 있다) */}
              <BlockedQuestion blocked={question.authorBlocked}>
                <p className={styles.content}>{question.content}</p>
              </BlockedQuestion>
              <div className="b-toolbar">
                <div className={styles.jumps}>
                  <QuestionLikeButton
                    questionId={question.id}
                    count={question.likeCount}
                    liked={question.likedByMe}
                    mine={question.mine}
                  />
                  <a href="#recommendations" className="b-vote">
                    <Icon name="item" size={16} />
                    추천 아이템 <span className="num">{question.recommendationCount}</span>
                  </a>
                  <a href="#comments" className="b-vote">
                    <Icon name="comment" size={16} />
                    댓글 <span className="num">{question.commentCount}</span>
                  </a>
                </div>
                <div className={styles.tools}>
                  {/* 해결 표시는 질문한 사람만 바꿀 수 있다 */}
                  {question.mine && <SolveButton questionId={question.id} solved={question.solved} />}
                  <SaveButton path={`/api/items/${question.id}/saved`} saved={saved} />
                  <ShareButton title={question.title} />
                  {/* 내가 쓴 글은 차단·신고할 수 없다 */}
                  {/* 이미 차단한 회원의 글이면 차단 버튼을 두지 않는다 */}
                  {!question.mine && !question.authorBlocked && (
                    <BlockButton nickname={question.authorNickname} path={`/api/items/${question.id}/block-author`} />
                  )}
                  {!question.mine && (
                    <ReportButton
                      className="b-btn b-btn-ghost b-btn-sm"
                      reported={question.accusedByMe}
                      target={{ label: `${question.authorNickname} 님의 질문`, path: `/api/items/${question.id}/accuses` }}
                    />
                  )}
                </div>
              </div>
            </article>

            <Recommendations questionId={question.id} recommendations={recommendations} asGuest={asGuest} />

            <Comments
              // 댓글 목록은 처음 받은 값을 상태에 담아 두므로, 토큰 재발급 뒤 다시 그려도 공감 여부가 그대로 남는다.
              // 재발급 뒤 asGuest가 바뀌면 key가 바뀌어 새 목록으로 다시 시작한다.
              // 질문 글·추천 아이템에서 차단한 뒤 다시 그리면 그 회원의 댓글이 가려진 목록으로 바뀌어야 해서, 가려진 댓글도 key에 넣는다.
              key={`${question.id}-${asGuest ? "guest" : "viewer"}-${blockedCommentKey(comments.content)}`}
              questionId={question.id}
              commentCount={question.commentCount}
              initialPage={comments}
              pageSize={COMMENT_PAGE_SIZE}
              asGuest={asGuest}
            />

            <nav aria-label="글 이동">
              <ul className={styles.adjacent}>
                {[
                  { label: "이전 글", link: adjacent.previous },
                  { label: "다음 글", link: adjacent.next },
                ].map(({ label, link }) => (
                  <li key={label}>
                    {link ? (
                      <Link href={`/item/${link.id}`} className="b-rowlink">
                        <span className={styles.adjacentLabel}>{label}</span>
                        <b className={styles.adjacentTitle}>{link.title}</b>
                      </Link>
                    ) : (
                      <div className="b-rowlink">
                        <span className={styles.adjacentLabel}>{label}</span>
                        <span className={`b-mut ${styles.adjacentTitle}`}>
                          {label === "이전 글" ? "첫 번째 글이에요" : "마지막 글이에요"}
                        </span>
                      </div>
                    )}
                  </li>
                ))}
              </ul>
            </nav>

            <Link
              href={`/item/cate/${question.category.slug}/${question.subcategory.slug}`}
              className={`b-btn b-btn-sec ${styles.back}`}
            >
              <Icon name="list" size={16} />
              목록으로
            </Link>
          </div>

          <aside className={`b-aside ${styles.aside}`}>
            {conditions.length > 0 && (
              <section>
                <h2>질문자가 찾는 조건</h2>
                <dl className={styles.conditions}>
                  {conditions.map(({ label, value }) => (
                    <div key={label}>
                      <dt>{label}</dt>
                      <dd>{value}</dd>
                    </div>
                  ))}
                </dl>
              </section>
            )}

            <section>
              <h2>{question.subcategory.label}의 다른 질문</h2>
              {similarQuestions.length === 0 ? (
                <p className="b-mut b-fs-small">아직 다른 질문이 없어요.</p>
              ) : (
                <ul className={styles.similar}>
                  {similarQuestions.map((other) => (
                    <li key={other.id}>
                      <Link href={`/item/${other.id}`} className={styles.similarLink}>
                        <b>{other.title}</b>
                        <span className={styles.similarMeta}>
                          {answerLabel(other.recommendationCount, other.solved)} · 댓글 {other.commentCount}
                        </span>
                      </Link>
                    </li>
                  ))}
                </ul>
              )}
            </section>

            {category && (
              <section>
                <h2>{category.name} 카테고리</h2>
                <ul className="b-chips">
                  {category.subcategories.map((subcategory) => {
                    const selected = subcategory.slug === question.subcategory.slug;

                    return (
                      <li key={subcategory.slug}>
                        <Link
                          href={`/item/cate/${category.slug}/${subcategory.slug}`}
                          aria-current={selected ? "page" : undefined}
                          className="b-chip"
                        >
                          {subcategory.name}
                        </Link>
                      </li>
                    );
                  })}
                </ul>
              </section>
            )}
          </aside>
        </div>
      </div>
    </main>
  );
}

/** 가려진(차단한 회원의) 댓글·답글 id. 차단해서 바뀌면 댓글 목록을 새로 시작하게 Comments의 key에 넣는다 */
function blockedCommentKey(comments: ItemComment[]): string {
  return comments
    .flatMap((comment) => [comment, ...comment.replies])
    .filter((comment) => comment.blocked)
    .map((comment) => comment.id)
    .join(".");
}
