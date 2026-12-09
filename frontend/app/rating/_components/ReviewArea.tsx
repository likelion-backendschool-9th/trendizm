"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState, type FormEvent } from "react";
import styles from "@/app/rating/_components/ReviewArea.module.css";
import Stars from "@/app/rating/_components/Stars";
import { formatDate } from "@/app/rating/_lib/format";
import {
  REVIEW_SORTS,
  type RatingReviewItem,
  type RatingReviewSaveResult,
  type ReviewSort,
  type Sentiment,
} from "@/app/rating/_lib/types";
import { useBToast } from "@/components/BToast";
import Icon from "@/components/Icon";
import LoginPrompt from "@/components/LoginPrompt";
import ReportModal from "@/components/ReportModal";
import { apiFetch } from "@/lib/api/client";
import { ApiError, type PageResponse } from "@/lib/api/types";
import { REVIEW_REWARD_POINT } from "@/lib/points";
import { useScrollToHash } from "@/lib/useScrollToHash";

type ReviewAreaProps = {
  contentId: number;
  sentiment: Sentiment;
  /** 서버에서 받은 첫 페이지(최신순) */
  initialPage: PageResponse<RatingReviewItem>;
  /** 서버에서 받은 내 후기 (GET /api/ratings/{id}/reviews/me). 없거나 로그인하지 않았으면 null */
  initialMyReview: RatingReviewItem | null;
  /** "몇 화까지 봤는지"를 물어볼지 (회차가 있는 소분류) */
  askProgress: boolean;
  /** 서버가 로그인 없이 그렸는지(renderedAsGuest). 그렇다면 폼 대신 로그인 안내를 보인다 */
  asGuest: boolean;
  /** 공개된 콘텐츠인지. 출시 예정 콘텐츠는 후기를 받지 않아 폼 대신 안내를 보인다(백엔드 saveReview, RATING_CONTENT_NOT_RELEASED) */
  released: boolean;
};

const PAGE_SIZE = 10;
const BODY_MAX = 2000;
const WARNING_MAX = 50;
/**
 * 눈에 보이는 글자가 하나라도 있는지. 백엔드 TextPattern.HAS_VISIBLE과 같은 기준이다.
 * trim()은 일반 공백만 지워서, 한글 채움 문자(ㅤ)·폭 없는 공백만 쓴 경고문도 통과시킨다.
 * 서버는 그런 경고문을 null로 저장해 가리기가 풀리므로, 화면에서 먼저 막는다.
 */
const VISIBLE_CHAR = /[^\s\p{Z}\p{Cc}\p{Cf}\u115F\u1160\u3164\uFFA0\u2800]/u;
const SENTIMENT_NAME: Record<Sentiment, string> = { like: "좋아요", dislike: "싫어요" };

// 고른 쪽(좋아요·싫어요) 후기 목록과 후기 작성·수정 폼.
// 정렬·더 보기·공감은 apiFetch로 직접 부르고, 저장하면 목록을 다시 받고 위쪽 집계는 router.refresh()로 새로 그린다.
// 저장 API는 이미 쓴 후기가 있으면 수정한다. 내 후기는 불러온 목록이나, 서버에서 따로 받은 내 후기(initialMyReview)로 폼을 채운다.
// 후기는 가는 선으로 나눈 줄이고, 줄 아래 오른쪽에 신고·공감 버튼을 둔다. 배치는 ReviewArea.module.css.
export default function ReviewArea({
  contentId,
  sentiment,
  initialPage,
  initialMyReview,
  askProgress,
  asGuest,
  released,
}: ReviewAreaProps) {
  const router = useRouter();
  // 로그인 뒤 "#review-form"으로 돌아오면 후기 폼으로 옮긴다(LoginPrompt anchor)
  useScrollToHash("review-form");
  const [sort, setSort] = useState<ReviewSort>("latest");
  const [reviews, setReviews] = useState(initialPage.content);
  const [page, setPage] = useState(initialPage.page);
  const [hasNext, setHasNext] = useState(initialPage.hasNext);
  const [totalElements, setTotalElements] = useState(initialPage.totalElements);
  const [loading, setLoading] = useState(false);
  /** 가린 후기 중 "눌러서 보기"를 누른 후기 id */
  const [revealed, setRevealed] = useState<Set<number>>(() => new Set());

  function reveal(reviewId: number) {
    setRevealed((current) => new Set(current).add(reviewId));
  }

  async function fetchPage(nextSort: ReviewSort, nextPage: number) {
    return apiFetch<PageResponse<RatingReviewItem>>(
      `/api/ratings/${contentId}/reviews?sentiment=${sentiment}&sort=${nextSort}&page=${nextPage}&size=${PAGE_SIZE}`,
      { redirectOnUnauthorized: false },
    );
  }

  async function changeSort(nextSort: ReviewSort) {
    setLoading(true);
    try {
      const first = await fetchPage(nextSort, 0);
      setSort(nextSort);
      setReviews(first.content);
      setPage(first.page);
      setHasNext(first.hasNext);
      setTotalElements(first.totalElements);
    } finally {
      setLoading(false);
    }
  }

  async function loadMore() {
    setLoading(true);
    try {
      const next = await fetchPage(sort, page + 1);
      setReviews((current) => [...current, ...next.content]);
      setPage(next.page);
      setHasNext(next.hasNext);
    } finally {
      setLoading(false);
    }
  }

  /** 공감·취소. 화면을 먼저 바꾸고, 실패하면 되돌린다 */
  async function toggleLike(target: RatingReviewItem) {
    const update = (liked: boolean) =>
      setReviews((current) =>
        current.map((review) =>
          review.id === target.id
            ? { ...review, likedByMe: liked, likeCount: review.likeCount + (liked ? 1 : -1) }
            : review,
        ),
      );
    update(!target.likedByMe);
    try {
      await apiFetch(`/api/ratings/reviews/${target.id}/likes`, {
        method: target.likedByMe ? "DELETE" : "POST",
      });
    } catch {
      update(target.likedByMe);
    }
  }

  // 저장 후 안내. 폼은 저장하면 새 내용으로 다시 그려지므로 안내는 여기 둔다.
  // invalid는 저장 전에 막은 것(별점·경고문 누락)이라 오류 색으로 보인다
  const [notice, setNotice] = useState<{ text: string; moved?: Sentiment; invalid?: boolean } | null>(null);
  /** 신고 모달을 연 후기. null이면 닫혀 있다. 모달에 넘길 대상도 여기서 만든다 */
  const [reporting, setReporting] = useState<RatingReviewItem | null>(null);
  /** 이 화면에서 신고를 접수한(또는 이미 신고했다고 들은) 후기 id. 서버의 accusedByMe와 함께 "신고함"으로 보인다 */
  const [reportedIds, setReportedIds] = useState<ReadonlySet<number>>(() => new Set());
  const [toast, showToast] = useBToast();

  function markReported(message: string) {
    if (reporting) {
      setReportedIds((current) => new Set(current).add(reporting.id));
    }
    showToast(message);
  }

  async function afterSave(text: string, moved?: Sentiment) {
    setNotice({ text, moved });
    await changeSort(sort);
    router.refresh();
  }

  // 목록에 있으면 목록 쪽(공감 수 등이 최신), 없으면 따로 받은 내 후기로 폼을 채운다
  const myReview = reviews.find((review) => review.mine) ?? initialMyReview ?? undefined;

  return (
    <>
      <section className={styles.section}>
        <header className="b-toolbar">
          <h2 className="b-h-sec">
            {SENTIMENT_NAME[sentiment]} 후기 <span className="num">{totalElements}</span>
          </h2>
          <select
            aria-label="정렬"
            className="b-select b-select-sm"
            value={sort}
            onChange={(event) => changeSort(event.target.value as ReviewSort)}
            disabled={loading}
          >
            {REVIEW_SORTS.map((option) => (
              <option key={option.slug} value={option.slug}>
                {option.name}
              </option>
            ))}
          </select>
        </header>

        {reviews.length === 0 ? (
          <div className={`b-empty ${styles.empty}`}>
            <span className="b-empty-em" aria-hidden>
              <Icon name="comment" />
            </span>
            {/* 내 후기가 숨겨졌으면 새로 쓸 수 없으므로 작성을 권하지 않는다 */}
            <p>
              아직 {SENTIMENT_NAME[sentiment]} 후기가 없어요.
              {released && !myReview?.hiddenByAdmin && " 첫 후기를 남겨 보세요."}
            </p>
          </div>
        ) : (
          <ul>
            {reviews.map((review) => (
              <li key={review.id} className={styles.rv}>
                <p className={styles.who}>
                  <b>{review.authorNickname}</b>
                  {review.mine && <span className="b-tag b-tag-p">내 후기</span>}
                </p>
                <p className={styles.score}>
                  <Stars score={review.score} />
                  <span className="num b-fs-meta">{review.score.toFixed(1)}</span>
                  {review.progress !== null && <span className="b-tag">{review.progress}화까지 시청</span>}
                </p>
                {/* 작성자가 가린 후기는 제목·본문 대신 경고문과 "눌러서 보기"를 보여 준다. 내 후기는 가리지 않는다 */}
                {review.warning && !review.mine && !revealed.has(review.id) ? (
                  <div className={`b-note ${styles.hidden}`}>
                    <Icon name="alert" size={16} />
                    <p className={styles.hiddenText}>
                      <strong>작성자가 가린 후기예요</strong>
                      <br />
                      {review.warning}
                    </p>
                    <button type="button" className="b-btn b-btn-sec b-btn-sm" onClick={() => reveal(review.id)}>
                      눌러서 보기
                    </button>
                  </div>
                ) : (
                  <>
                    <strong className={styles.title}>{review.title}</strong>
                    {review.warning && (
                      <p className={styles.warning}>
                        <Icon name="alert" size={14} strokeWidth={2} />
                        {review.warning}
                      </p>
                    )}
                    <p className={styles.body}>{review.body}</p>
                  </>
                )}
                <div className={`b-toolbar ${styles.foot}`}>
                  <span className="b-mut b-fs-meta num">
                    {formatDate(review.createdAt)}
                    {review.updatedAt !== review.createdAt && " (수정됨)"}
                  </span>
                  <div className={styles.actions}>
                    {/* 내 후기는 신고할 수 없다. 이미 신고한 후기는 누를 수 없는 "신고함"이다 */}
                    {!review.mine &&
                      (review.accusedByMe || reportedIds.has(review.id) ? (
                        <button type="button" className="b-btn b-btn-ghost b-btn-sm" disabled>
                          신고함
                        </button>
                      ) : (
                        <button
                          type="button"
                          className="b-btn b-btn-ghost b-btn-sm"
                          onClick={() => setReporting(review)}
                        >
                          신고
                        </button>
                      ))}
                    <button
                      type="button"
                      className="b-vote"
                      onClick={() => toggleLike(review)}
                      aria-pressed={review.likedByMe}
                    >
                      <Icon name={review.likedByMe ? "heart-fill" : "heart"} size={16} />
                      공감 <span className="num">{review.likeCount}</span>
                    </button>
                  </div>
                </div>
              </li>
            ))}
          </ul>
        )}

        {hasNext && (
          <button
            type="button"
            className={`b-btn b-btn-sec ${styles.more}`}
            onClick={loadMore}
            disabled={loading}
            aria-busy={loading || undefined}
          >
            {/* 불러오는 동안에는 글자 자리에 점 3개를 보인다. 버튼 폭은 그대로 둔다 */}
            {loading ? (
              <>
                <span className="b-loading" aria-hidden>
                  <i />
                  <i />
                  <i />
                </span>
                <span className="sr-only">불러오는 중...</span>
              </>
            ) : (
              "후기 더 보기"
            )}
          </button>
        )}
      </section>

      {notice && (
        <p role="status" className={`b-note ${notice.invalid ? "b-note-err" : "b-note-ok"}`}>
          <span>
            {notice.text}
            {notice.moved && (
              <>
                {" "}
                <Link href={`/rating/${contentId}/${notice.moved}`} className={styles.noticeLink}>
                  {SENTIMENT_NAME[notice.moved]} 탭에서 보기 ›
                </Link>
              </>
            )}
          </span>
        </p>
      )}

      {!released ? (
        // 출시 예정 콘텐츠는 아직 보지 않은 것이라 후기를 받지 않는다(#272). 로그인해도 쓸 수 없으므로 로그인 안내보다 먼저 본다
        <section id="review-form" aria-label="후기 남기기" className={`b-formcol ${styles.form}`}>
          <h2 className="b-h-sec">후기 남기기</h2>
          <p className={`b-mut b-fs-small ${styles.notReleased}`}>아직 공개되지 않은 콘텐츠입니다. 나중에 다시 찾아주세요.</p>
        </section>
      ) : asGuest ? (
        // 로그인하지 않았으면 폼을 다 채운 뒤 로그인 화면으로 넘어가며 쓴 내용이 사라지므로, 먼저 로그인을 권한다
        <section id="review-form" aria-label="후기 남기기" className={`b-formcol ${styles.form}`}>
          <h2 className="b-h-sec">후기 남기기</h2>
          <LoginPrompt
            message={`로그인하면 후기를 남길 수 있어요. 처음 쓰면 ${REVIEW_REWARD_POINT}P를 드려요.`}
            anchor="review-form"
          />
        </section>
      ) : myReview?.hiddenByAdmin ? (
        <HiddenReview review={myReview} />
      ) : (
        <ReviewForm
          // 내 후기를 찾으면 그 내용으로 폼을 다시 채운다
          key={myReview ? `mine-${myReview.id}-${myReview.updatedAt}` : "new"}
          contentId={contentId}
          sentiment={sentiment}
          myReview={myReview}
          askProgress={askProgress}
          onSaved={afterSave}
          onInvalid={(text) => setNotice({ text, invalid: true })}
        />
      )}

      <ReportModal
        target={
          reporting && {
            label: `${reporting.authorNickname} 님의 후기`,
            path: `/api/ratings/reviews/${reporting.id}/accuses`,
          }
        }
        onClose={() => setReporting(null)}
        onDone={() => markReported("신고를 접수했어요")}
        onAlreadyReported={() => markReported("이미 신고한 글이에요")}
      />
      {toast}
    </>
  );
}

/** 관리자가 숨긴 내 후기. 저장하면 RATING_REVIEW_HIDDEN(403)이라 수정 폼 대신 안내와 내가 쓴 내용을 보인다 */
function HiddenReview({ review }: { review: RatingReviewItem }) {
  return (
    <section aria-label="내 후기" className={`b-formcol ${styles.form}`}>
      <h2 className="b-h-sec">내 후기</h2>
      <p className="b-note">
        <Icon name="alert" size={16} />
        <span>관리자가 숨긴 후기예요. 다른 사람에게 보이지 않고, 수정하거나 새로 쓸 수 없어요.</span>
      </p>
      <div className={styles.rv}>
        <p className={styles.score}>
          <span className="b-tag">{SENTIMENT_NAME[review.sentiment.slug as Sentiment]}</span>
          <Stars score={review.score} />
          <span className="num b-fs-meta">{review.score.toFixed(1)}</span>
          {review.progress !== null && <span className="b-tag">{review.progress}화까지 시청</span>}
        </p>
        <strong className={styles.title}>{review.title}</strong>
        {review.warning && (
          <p className={styles.warning}>
            <Icon name="alert" size={14} strokeWidth={2} />
            {review.warning}
          </p>
        )}
        <p className={styles.body}>{review.body}</p>
      </div>
    </section>
  );
}

function ReviewForm({
  contentId,
  sentiment,
  myReview,
  askProgress,
  onSaved,
  onInvalid,
}: {
  contentId: number;
  sentiment: Sentiment;
  myReview?: RatingReviewItem;
  askProgress: boolean;
  /** 저장에 성공하면 안내 문구와, 다른 탭으로 옮겨졌으면 그 탭을 넘긴다 */
  onSaved: (text: string, moved?: Sentiment) => Promise<void>;
  onInvalid: (text: string) => void;
}) {
  const [choice, setChoice] = useState<Sentiment>(
    (myReview?.sentiment.slug as Sentiment | undefined) ?? sentiment,
  );
  const [score, setScore] = useState(myReview?.score ?? 0);
  const [title, setTitle] = useState(myReview?.title ?? "");
  const [body, setBody] = useState(myReview?.body ?? "");
  const [progress, setProgress] = useState(myReview?.progress?.toString() ?? "");
  const [hide, setHide] = useState(Boolean(myReview?.warning));
  const [warning, setWarning] = useState(myReview?.warning ?? "");
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<ApiError | null>(null);

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (score < 1) {
      onInvalid("별점을 골라 주세요.");
      return;
    }
    if (hide && !VISIBLE_CHAR.test(warning)) {
      onInvalid("내용을 가리려면 경고문을 입력해 주세요.");
      return;
    }
    setSubmitting(true);
    setError(null);
    try {
      const result = await apiFetch<RatingReviewSaveResult>(`/api/ratings/${contentId}/reviews`, {
        method: "POST",
        body: {
          sentiment: choice,
          score,
          title: title.trim(),
          body: body.trim(),
          progress: askProgress && progress !== "" ? Number(progress) : null,
          // 가리기를 끄면 null을 보내 이전에 가린 후기도 다시 보이게 한다
          warning: hide ? warning.trim() : null,
        },
      });
      const saved = result.created
        ? result.rewardPoint > 0
          ? `후기를 등록했어요. ${result.rewardPoint}P가 적립됐어요!`
          : "후기를 등록했어요."
        : "후기를 수정했어요.";
      await onSaved(saved, choice !== sentiment ? choice : undefined);
    } catch (caught) {
      if (caught instanceof ApiError && caught.status !== 401) {
        setError(caught);
      }
    } finally {
      setSubmitting(false);
    }
  }

  const fieldError = (name: string) =>
    error?.fieldMessage(name) && <span className="b-err">{error.fieldMessage(name)}</span>;
  /** 서버가 그 칸의 오류를 알려 줬으면 입력칸 테두리를 오류 색으로 바꾼다 */
  const invalid = (name: string) => (error?.fieldMessage(name) ? true : undefined);

  return (
    <section id="review-form" aria-label="후기 남기기" className={`b-formcol ${styles.form}`}>
      <div>
        <h2 className="b-h-sec">{myReview ? "내 후기 수정" : "후기 남기기"}</h2>
        <p className="b-mut b-fs-small">콘텐츠마다 후기는 하나예요. 이미 쓴 후기가 있으면 수정돼요.</p>
      </div>

      {error && error.errors.length === 0 && (
        <p role="alert" className="b-note b-note-err">
          {error.message}
        </p>
      )}

      <form onSubmit={submit} className={styles.fields}>
        <div className="b-field">
          <span className="b-lab">이 콘텐츠, 어땠나요?</span>
          <div role="radiogroup" aria-label="좋아요/싫어요" className={`b-seg ${styles.choices}`}>
            {(["like", "dislike"] as const).map((option) => (
              <button
                key={option}
                type="button"
                role="radio"
                aria-checked={choice === option}
                onClick={() => setChoice(option)}
                className={styles.choice}
              >
                {SENTIMENT_NAME[option]}
              </button>
            ))}
          </div>
        </div>

        <div className={askProgress ? styles.pair : undefined}>
          <div className="b-field">
            <span className="b-lab">별점</span>
            <div role="radiogroup" aria-label="별점" className={styles.starpick}>
              {[1, 2, 3, 4, 5].map((star) => (
                <button
                  key={star}
                  type="button"
                  role="radio"
                  aria-checked={score === star}
                  aria-label={`${star}점`}
                  onClick={() => setScore(star)}
                  className={styles.star}
                  data-on={star <= score ? "" : undefined}
                >
                  ★
                </button>
              ))}
              <span className={styles.starHint}>{score > 0 ? `${score}점` : "별을 눌러 주세요"}</span>
            </div>
            {fieldError("score")}
          </div>

          {askProgress && (
            <label className="b-field">
              <span className="b-lab">
                시청 회차 <span className="b-mut b-fw-normal">(선택)</span>
              </span>
              <span className={styles.progress}>
                <input
                  type="number"
                  min={0}
                  inputMode="numeric"
                  value={progress}
                  onChange={(event) => setProgress(event.target.value)}
                  placeholder="예: 8"
                  aria-invalid={invalid("progress")}
                  className={`b-input ${styles.progressInput}`}
                />
                <span className="b-sub">화까지 시청</span>
              </span>
              {fieldError("progress")}
            </label>
          )}
        </div>

        <label className="b-field">
          <span className="b-lab">한줄 제목</span>
          <input
            value={title}
            onChange={(event) => setTitle(event.target.value)}
            required
            maxLength={100}
            placeholder="예: 연출이 정말 좋아요"
            aria-invalid={invalid("title")}
            className="b-input"
          />
          {fieldError("title")}
        </label>

        <label className="b-field">
          <span className="b-lab">후기</span>
          <textarea
            value={body}
            onChange={(event) => setBody(event.target.value)}
            required
            maxLength={BODY_MAX}
            rows={5}
            placeholder="어떤 점이 좋았는지, 아쉬웠는지 알려 주세요"
            aria-invalid={invalid("body")}
            className="b-textarea"
          />
          <span className={`b-hint num ${styles.counter}`}>
            {body.length} / {BODY_MAX}
          </span>
          {fieldError("body")}
        </label>

        <fieldset className="b-field">
          <label className="b-check">
            <input type="checkbox" checked={hide} onChange={(event) => setHide(event.target.checked)} />
            내용 가리기 (스포일러·결말 등이 있으면 다른 사람이 눌러야 보이게 해요)
          </label>
          {hide && (
            <label className="b-field">
              <span className="b-lab">가린 후기 위에 보여 줄 경고문</span>
              <input
                value={warning}
                onChange={(event) => setWarning(event.target.value)}
                required
                maxLength={WARNING_MAX}
                placeholder="예: 12화 결말 포함"
                aria-invalid={invalid("warning")}
                className="b-input"
              />
              <span className={`b-hint num ${styles.counter}`}>
                {warning.length} / {WARNING_MAX}
              </span>
              {fieldError("warning")}
            </label>
          )}
        </fieldset>

        <div className="b-toolbar">
          {/* 보상은 처음 쓸 때 한 번만 준다. 이미 쓴 후기를 고치는 중에는 안내하지 않는다 */}
          {!myReview && <span className="b-mut b-fs-small">처음 쓰면 {REVIEW_REWARD_POINT}P를 드려요</span>}
          <button type="submit" className={`b-btn b-btn-pri ${styles.submit}`} disabled={submitting}>
            {submitting ? "저장 중..." : myReview ? "수정하기" : "등록하기"}
          </button>
        </div>
      </form>
    </section>
  );
}
