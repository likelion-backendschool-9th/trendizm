"use client";

import Link from "next/link";
import { useId, useState } from "react";
import styles from "@/app/admin/accuses/_components/Accuses.module.css";
import { actionInfo, openActions, undoAction, type AccuseAction } from "@/app/admin/accuses/_lib/actions";
import {
  CLOSE_ACTION_LABELS,
  formatDateTime,
  reasonLabel,
  STATUS_LABELS,
  type AccuseDetail,
  type AccuseRecommendation,
  type AccuseStatus,
  type AccuseSummary,
  type ClosedAction,
  type CloseAction,
} from "@/app/admin/accuses/_lib/types";
import { AD_DISCLOSURES } from "@/app/item/_lib/adDisclosure";
import Icon from "@/components/Icon";
import { apiFetch } from "@/lib/api/client";
import { ApiError } from "@/lib/api/types";

type AccuseCardProps = {
  accuse: AccuseSummary;
  view: AccuseStatus;
  /** 이 화면에서 방금 한 처리. 아직이면 null */
  done: CloseAction | null;
  onAction: (action: AccuseAction) => void;
};

// 신고가 들어온 대상 하나: 종류·제목, 속한 곳, 내용, 신고 수와 사유, 처리 버튼, 펼쳐 보는 신고 내용.
export default function AccuseCard({ accuse, view, done, onAction }: AccuseCardProps) {
  const detailId = useId();
  const [opened, setOpened] = useState(false);
  const [details, setDetails] = useState<AccuseDetail[] | null>(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const undo = undoAction(accuse);
  const shown = done ?? accuse.closeAction;
  const statusLabel = accuse.status ? STATUS_LABELS[accuse.status] : null;

  /** 처음 펼칠 때만 받는다. 실패했으면 다시 펼칠 때 또 시도한다 */
  async function toggle() {
    setOpened(!opened);
    if (opened || details || loading) return;
    setLoading(true);
    setError(null);
    try {
      // 방금 처리한 카드는 대기 신고가 이미 닫혔으므로 처리된 신고에서 찾는다
      const loaded = await apiFetch<AccuseDetail[]>(
        `/api/admin/accuses/${accuse.type}/${accuse.targetId}?status=${done ? "closed" : view}`,
      );
      setDetails(done ? lastClosed(loaded) : loaded);
    } catch (caught) {
      setError(caught instanceof ApiError ? caught.message : "신고 내용을 불러오지 못했어요.");
    } finally {
      setLoading(false);
    }
  }

  return (
    <li className={styles.card}>
      <div className={styles.head}>
        <span className="badge">{accuse.typeLabel}</span>
        {accuse.title && <h2 className={styles.title}>{accuse.title}</h2>}
        {statusLabel && !done && <span className="badge badge-outline">{statusLabel}</span>}
        {accuse.editedAfterAccuse && (
          <span className="badge badge-danger">{view === "open" ? "신고 후 수정됨" : "처리 후 수정됨"}</span>
        )}
      </div>

      {accuse.status === null ? (
        <p className={styles.meta}>대상을 찾을 수 없어요. 신고만 닫을 수 있어요.</p>
      ) : (
        <>
          {accuse.warning && (
            <p className={styles.meta}>
              <span>작성자가 쓴 경고문: {accuse.warning}</span>
            </p>
          )}
          {accuse.text && <p className={styles.text}>{accuse.text}</p>}
          {accuse.recommendation && <Recommendation recommendation={accuse.recommendation} />}
          <p className={styles.meta}>
            <span>작성자 {accuse.authorNickname}</span>
            <Context accuse={accuse} />
          </p>
        </>
      )}

      <div className={styles.reasons}>
        <span className="badge badge-danger num">{`신고 ${accuse.count}건`}</span>
        {Object.entries(accuse.reasonCounts).map(([reason, count]) => (
          <span key={reason} className="badge badge-outline">
            {reasonLabel(reason)} <span className="num">{count}</span>
          </span>
        ))}
        <time dateTime={accuse.lastAt} className={styles.time}>
          {view === "open" ? "마지막 신고" : "처리"} {formatDateTime(accuse.lastAt)}
        </time>
      </div>

      <div className={styles.actions}>
        {view === "open" && !done ? (
          openActions(accuse).map((action) => (
            <button
              key={action}
              type="button"
              className={`btn btn-sm ${
                action === "dismissed" ? "btn-ghost" : actionInfo(action, accuse).danger ? "btn-danger" : "btn-secondary"
              }`}
              onClick={() => onAction(action)}
            >
              {actionInfo(action, accuse).label}
            </button>
          ))
        ) : (
          <span className="badge badge-ink">{doneLabel(shown)}</span>
        )}
        {view === "closed" && shown === "auto_hidden" && accuse.status === "hidden" && (
          <button
            type="button"
            className="btn btn-sm btn-secondary"
            onClick={() => onAction("confirm_auto_hide")}
          >
            {actionInfo("confirm_auto_hide", accuse).label}
          </button>
        )}
        {view === "closed" && undo && (
          <button type="button" className="btn btn-sm btn-secondary" onClick={() => onAction(undo)}>
            {actionInfo(undo, accuse).label}
          </button>
        )}
        <button
          type="button"
          className={`btn btn-sm btn-ghost ${styles.toggle}`}
          aria-expanded={opened}
          aria-controls={detailId}
          onClick={() => void toggle()}
        >
          {opened ? "신고 내용 접기" : "신고 내용 보기"}
          <Icon name={opened ? "chevron-up" : "chevron-down"} size={14} strokeWidth={2} />
        </button>
      </div>

      <div id={detailId} hidden={!opened}>
        {error ? (
          <p role="alert" className="field-error">
            {error}
          </p>
        ) : !details ? (
          <p role="status" className={styles.meta}>
            불러오는 중...
          </p>
        ) : details.length === 0 ? (
          <p className={styles.meta}>남은 신고가 없어요. 다른 관리자가 먼저 처리했을 수 있어요.</p>
        ) : (
          <>
            {changedContents(details, accuse.text).map((detail) => (
              <section key={detail.id} className={styles.before}>
                <h3 className={styles.beforeTitle}>
                  신고 당시 글 <span className="num">{formatDateTime(detail.createdAt)}</span>
                </h3>
                <p className={styles.text}>{detail.targetContent}</p>
              </section>
            ))}
            <ul className={styles.details}>
              {details.map((detail) => (
                <li key={detail.id}>
                  <span className="badge">{reasonLabel(detail.reason)}</span>
                  <p className={detail.description ? styles.description : styles.meta}>
                    {detail.description ?? "내용 없음"}
                  </p>
                  <span className={styles.reporter}>
                    {detail.reporterNickname} · <span className="num">{formatDateTime(detail.createdAt)}</span>
                  </span>
                </li>
              ))}
            </ul>
          </>
        )}
      </div>
    </li>
  );
}

/** 카드에 보이는 지금 글과 다른 신고 당시 글. 먼저 신고된 순서이고, 같은 글을 여러 명이 신고했으면 첫 신고만 남긴다 */
function changedContents(details: AccuseDetail[], text: string | null) {
  const seen = new Set(text === null ? [] : [text]);
  return [...details]
    .sort((a, b) => a.id - b.id)
    .filter((detail) => {
      // 배포 중에 새 화면이 옛 백엔드의 응답을 받으면 값이 아예 없다(undefined)
      if (detail.targetContent == null || seen.has(detail.targetContent)) return false;
      seen.add(detail.targetContent);
      return true;
    });
}

/** 마지막 처리로 닫힌 신고만. 한 번의 처리로 닫힌 신고는 처리 시각이 모두 같다. 예전에 처리한 신고가 섞이면 카드의 신고 수와 달라진다 */
function lastClosed(details: AccuseDetail[]) {
  const closedAts = details.map((detail) => detail.closedAt ?? "").sort();
  return details.filter((detail) => detail.closedAt === closedAts.at(-1));
}

/** 처리 결과를 남기기 전에 닫힌 신고는 어떤 처리였는지 모른다(closeAction null) */
function doneLabel(action: ClosedAction | null) {
  return action ? `${CLOSE_ACTION_LABELS[action]} 처리됨` : "처리됨";
}

/** 추천 아이템이 광고인지 판단할 내용. 관리자는 포인트로 열지 않고 여기서 본다 */
function Recommendation({ recommendation }: { recommendation: AccuseRecommendation }) {
  const { seller, linkUrl, imageUrl, adDisclosures } = recommendation;
  const chosen = AD_DISCLOSURES.filter((option) => adDisclosures.includes(option.slug));
  return (
    <div className={styles.recommendation}>
      {imageUrl && (
        // 사용자가 입력한 외부 이미지 주소라 next/image의 허용 도메인 설정을 쓸 수 없다
        // eslint-disable-next-line @next/next/no-img-element
        <img
          src={imageUrl}
          alt="추천 아이템 이미지"
          width={96}
          height={96}
          // 화면에 보일 때만 받고, 이미지를 올린 사이트에 관리자 화면 주소를 보내지 않는다
          loading="lazy"
          referrerPolicy="no-referrer"
          className={styles.image}
        />
      )}
      <dl className={styles.facts}>
        <dt>작성자 광고 표시</dt>
        <dd>{chosen.map((option) => option.label).join(", ")}</dd>
        <dt>판매처</dt>
        <dd>{seller ?? "적지 않음"}</dd>
        <dt>상품 링크</dt>
        <dd>
          {linkUrl ? (
            <a href={linkUrl} target="_blank" rel="noopener noreferrer" className={styles.link}>
              {linkUrl}
              <Icon name="external" size={12} />
            </a>
          ) : (
            "적지 않음"
          )}
        </dd>
      </dl>
    </div>
  );
}

/** 대상이 속한 곳. 사용자 화면에서 볼 수 있으면 링크로 둔다 */
function Context({ accuse }: { accuse: AccuseSummary }) {
  const { type, contextId, contextTitle, contextUrl, contextHidden } = accuse;
  if (!contextTitle) return null;

  if (type.startsWith("meme")) {
    return (
      <>
        <span>단어 ‘{contextTitle}’</span>
        {/* 사용자가 등록한 주소라 http(s)일 때만 연다 */}
        {contextUrl && /^https?:\/\//i.test(contextUrl) && (
          <a href={contextUrl} target="_blank" rel="noopener noreferrer" className={styles.link}>
            출처 열기
            <Icon name="external" size={12} />
          </a>
        )}
      </>
    );
  }
  if (type === "rating-reviews") {
    return <span>콘텐츠 ‘{contextTitle}’</span>;
  }
  return (
    <>
      {type !== "item-questions" && (
        <span>
          질문 ‘{contextTitle}’{contextHidden && " (숨긴 글)"}
        </span>
      )}
      {/* 숨긴 질문 글은 사용자 화면이 404라 링크를 두지 않는다 */}
      {!contextHidden && (
        <Link href={`/item/${contextId}`} target="_blank" prefetch={false} className={styles.link}>
          질문 글 열기
          <Icon name="external" size={12} />
        </Link>
      )}
    </>
  );
}
