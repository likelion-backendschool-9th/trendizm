"use client";

import { useRef, useState, type KeyboardEvent } from "react";
import styles from "@/app/admin/ranking/_components/RankingUncategorized.module.css";
import { THUMBNAIL_TYPES, errorMessages, thumbnailFileError, type LinkPatch } from "@/app/admin/ranking/_lib/api";
import {
  LINK_TITLE_MAX_LENGTH,
  LINK_URL_MAX_LENGTH,
  isEmptySlot,
  linkUrlError,
  patchLink,
  singleLine,
  type BoardLink,
  type BoardSlot,
} from "@/app/admin/ranking/_lib/board";
import Icon from "@/components/Icon";

type RankingUncategorizedProps = {
  /** 편집 중인 미분류 스냅샷(1~10위). 줄의 순서가 순위다 */
  slots: BoardSlot[];
  /** 마지막으로 적용한 스냅샷. 링크 줄마다 고친 것이 있는지 볼 때 쓴다 */
  applied: BoardSlot[];
  /** 적용하지 않은 변경이 있는지 */
  dirty: boolean;
  /** 이 순위를 수집한 시각. 아직 수집 전이면 null */
  collectedAt: string | null;
  /** 입력칸을 고치거나 썸네일을 바꾸거나 지웠을 때. 편집 중인 판만 바뀐다 */
  onChange: (slots: BoardSlot[]) => void;
  /**
   * 링크 하나의 제목·주소·썸네일을 바로 저장하고 저장한 값을 돌려준다. 실패하면 던진다.
   * 링크 줄의 체크 버튼과 오른쪽 위 '적용'(바뀐 링크마다 차례로)이 부른다
   */
  onApplyLink: (linkKey: string, patch: LinkPatch) => Promise<LinkPatch>;
  /** 오른쪽 위 '되돌리기'. 적용하지 않은 변경을 버리고 마지막으로 적용한 판으로 돌아간다 */
  onRevert: () => void;
  /** 서버에서 다시 불러온다. 적용하지 않은 변경이 있으면 화면(page)이 버려도 되는지 먼저 묻는다 */
  onReload: () => void;
  /** 고른 이미지 파일의 미리보기 주소를 만든다 */
  onPreview: (file: File) => string;
};

type Notice =
  | { kind: "applied"; savedCount: number }
  | { kind: "invalid"; messages: string[] }
  | { kind: "failed"; savedCount: number; messages: string[] };

/** 마지막으로 적용한 값과 다른지. 적용한 값이 없으면(아직 저장하지 않은 링크) 바뀐 것으로 본다 */
function linkChanged(link: BoardLink, appliedLink: BoardLink | undefined): boolean {
  return (
    !appliedLink ||
    singleLine(link.title) !== singleLine(appliedLink.title) ||
    link.url.trim() !== appliedLink.url ||
    link.thumbnailUrl !== appliedLink.thumbnailUrl
  );
}

// 미분류 카테고리 보기(관리자). 수집했지만 카테고리를 정하지 못한 키워드라 사용자 화면(/ranking)에는 나오지 않는다.
// 다른 카테고리처럼 순위별 편집판을 펼치지 않고, 위쪽 '키워드 목록'에 알약(순위 | 키워드)을 늘어놓고,
// 알약을 누르면 그 키워드의 관련 링크를 아래쪽 '링크 목록'(관리자 표)에 보인다. 처음에는 가장 높은 순위의 키워드를 보인다.
// 미분류에서는 있는 링크의 제목·주소·썸네일만 고친다. 키워드·순위를 바꾸거나 링크를 넣고 빼지 않는다
// (서버도 미분류의 편집판 저장·새 수집분을 받지 않는다).
// 링크 목록의 제목·주소는 입력칸이고, 고친 내용(썸네일 바꾸기·지우기 포함)은 편집 중인 판에 모인다. 적용은 두 가지이고, 둘 다 서버에 저장한다.
// - 관리 칸의 체크 버튼: 그 줄의 제목·주소·썸네일만 바로 저장한다(편집판의 링크 줄과 같다).
// - 오른쪽 위 '적용': 바뀐 링크를 체크 버튼과 같은 API로 하나씩 차례로 저장한다. 주소가 틀린 링크가 있으면 아무것도 보내지 않는다.
//   하나씩 저장하므로 중간에 실패하면 앞의 링크는 저장되고, 실패한 링크는 고친 내용이 줄에 남는다.
// 오른쪽 위 '되돌리기'는 적용하지 않은 변경을 버리고 마지막으로 적용한 판으로 돌아간다(편집판의 되돌리기와 같다).
// 저장한 줄은 이미 서버에 있는 것이라 되돌리지 않는다.
export default function RankingUncategorized({
  slots,
  applied,
  dirty,
  collectedAt,
  onChange,
  onApplyLink,
  onRevert,
  onReload,
  onPreview,
}: RankingUncategorizedProps) {
  const keywords = slots
    .map((slot, index) => ({ rank: index + 1, slot }))
    .filter(({ slot }) => !isEmptySlot(slot));
  // 고른 키워드의 줄 key. 고르기 전이거나 다시 불러와 없어졌으면 첫 키워드를 본다
  const [selectedKey, setSelectedKey] = useState<string | null>(null);
  const selected = keywords.find(({ slot }) => slot.key === selectedKey) ?? keywords[0] ?? null;
  // 링크 key → 주소 오류. 오른쪽 위 '적용'은 모든 키워드의 링크를 검사하므로 다른 키워드의 오류도 여기 남는다
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [notice, setNotice] = useState<Notice | null>(null);
  // 오른쪽 위 '적용'으로 저장하는 중인지, 체크 버튼으로 저장 중인 링크의 key.
  // 링크를 저장하는 동안 '적용'을 누르면 예전 값으로 덮어쓸 수 있어서 둘 다 기다린다
  const [saving, setSaving] = useState(false);
  const [savingKeys, setSavingKeys] = useState<ReadonlySet<string>>(new Set());
  const busy = saving || savingKeys.size > 0;
  const appliedLinks = new Map(applied.flatMap((slot) => slot.links).map((link) => [link.key, link]));

  function setError(linkKey: string, message: string | null) {
    setErrors((prev) => {
      const next = { ...prev };
      if (message === null) {
        delete next[linkKey];
      } else {
        next[linkKey] = message;
      }
      return next;
    });
  }

  function change(next: BoardSlot[]) {
    setNotice(null);
    onChange(next);
  }

  /**
   * 보낼 제목. 입력칸은 한 줄로 보여 주므로, 고친 제목만 다듬어(앞뒤 빈칸, 빈 제목은 null) 보낸다.
   * 고치지 않았으면 원래 제목(줄바꿈 포함)을 그대로 보내 캡션이 한 줄로 바뀌지 않게 한다
   */
  function titleToSave(link: BoardLink): string | null {
    const before = appliedLinks.get(link.key);
    return before && singleLine(link.title) === singleLine(before.title) ? before.title : singleLine(link.title) || null;
  }

  // 한 줄 적용: 그 줄의 주소만 검사하고, 제목·주소·썸네일을 바로 저장한다
  async function applyLink(slot: BoardSlot, link: BoardLink) {
    const url = link.url.trim();
    const urlError = linkUrlError(url, slot, link.key);
    setError(link.key, urlError);
    if (urlError || savingKeys.has(link.key)) {
      return;
    }
    setSavingKeys((prev) => new Set(prev).add(link.key));
    try {
      await onApplyLink(link.key, { title: titleToSave(link), url, thumbnailUrl: link.thumbnailUrl });
    } catch (caught) {
      setError(link.key, errorMessages(caught, "저장하지 못했습니다. 잠시 후 다시 시도해 주세요.").join(" "));
    } finally {
      setSavingKeys((prev) => {
        const next = new Set(prev);
        next.delete(link.key);
        return next;
      });
    }
  }

  // 일괄 적용: 바뀐 링크의 주소를 모든 키워드에서 검사하고, 틀린 것이 없으면 바뀐 링크를 하나씩 차례로 저장한다.
  // 미분류는 판을 통째로 저장하지 않는다(서버가 받지 않는다). 실패한 링크는 건너뛰고 끝까지 저장한 뒤 모아서 알린다
  async function applyAll() {
    const nextErrors: Record<string, string> = {};
    const messages: string[] = [];
    const pending: { label: string; link: BoardLink }[] = [];
    keywords.forEach(({ rank, slot }) => {
      slot.links.forEach((link, index) => {
        if (!linkChanged(link, appliedLinks.get(link.key))) {
          return;
        }
        const label = `${rank}위 ${slot.keyword} · ${index + 1}번째 링크`;
        const urlError = linkUrlError(link.url.trim(), slot, link.key);
        if (urlError) {
          nextErrors[link.key] = urlError;
          messages.push(`${label}: ${urlError}`);
        }
        pending.push({ label, link });
      });
    });
    setErrors(nextErrors);
    if (messages.length > 0) {
      setNotice({ kind: "invalid", messages });
      return;
    }
    setNotice(null);
    setSaving(true);
    const failed: string[] = [];
    for (const { label, link } of pending) {
      try {
        await onApplyLink(link.key, { title: titleToSave(link), url: link.url.trim(), thumbnailUrl: link.thumbnailUrl });
      } catch (caught) {
        const reason = errorMessages(caught, "저장하지 못했습니다. 잠시 후 다시 시도해 주세요.").join(" ");
        setError(link.key, reason);
        failed.push(`${label}: ${reason}`);
      }
    }
    setSaving(false);
    const savedCount = pending.length - failed.length;
    setNotice(failed.length > 0 ? { kind: "failed", savedCount, messages: failed } : { kind: "applied", savedCount });
  }

  // 되돌리기: 남아 있던 주소 오류와 안내도 함께 지운다
  function revert() {
    setErrors({});
    setNotice(null);
    onRevert();
  }

  return (
    <div className={styles.view}>
      <div className={styles.bar}>
        <p className={`num ${styles.collectedAt}`}>
          {collectedAt ? (
            <time dateTime={collectedAt}>{formatDateTime(collectedAt)} 수집</time>
          ) : (
            "아직 수집한 키워드가 없습니다"
          )}
        </p>
        <div className={styles.barActions}>
          <button type="button" className="btn btn-sm btn-ghost" disabled={busy} onClick={onReload}>
            <Icon name="refresh" size={16} />
            다시 불러오기
          </button>
          <button type="button" className="btn btn-sm btn-secondary" disabled={busy || !dirty} onClick={revert}>
            되돌리기
          </button>
          <button
            type="button"
            className="btn btn-sm btn-primary"
            disabled={busy || !dirty}
            aria-busy={saving || undefined}
            onClick={applyAll}
          >
            <Icon name="check" size={16} />
            {saving ? "저장 중…" : "적용"}
          </button>
        </div>
      </div>

      <p className={styles.desc}>
        카테고리를 정하지 못한 키워드입니다. 사용자 화면에는 보이지 않습니다.
      </p>

      {(notice?.kind === "invalid" || notice?.kind === "failed") && (
        <div role="alert" className={`notice notice-danger ${styles.notice}`}>
          <Icon name="alert" size={18} className={styles.noticeIcon} />
          <div className={styles.noticeBody}>
            <p>
              {notice.kind === "invalid"
                ? "주소가 틀린 링크가 있어 적용하지 않았습니다."
                : `${notice.savedCount > 0 ? `링크 ${notice.savedCount}개는 저장했지만, ` : ""}아래 링크는 저장하지 못했습니다. 고친 내용은 그 줄에 그대로 남아 있습니다.`}
            </p>
            <ul className={styles.noticeList}>
              {notice.messages.map((message) => (
                <li key={message}>{message}</li>
              ))}
            </ul>
          </div>
        </div>
      )}
      {notice?.kind === "applied" && (
        <div role="status" className={`notice ${styles.notice}`}>
          <Icon name="info" size={18} className={styles.noticeIcon} />
          <p className={styles.noticeBody}>링크 {notice.savedCount}개를 저장했습니다.</p>
        </div>
      )}

      {keywords.length === 0 ? (
        <div className="panel empty">
          <Icon name="trend" size={28} />
          <p className="empty-title">미분류 키워드가 없습니다.</p>
          <p>수집한 키워드 중 카테고리를 정하지 못한 것이 생기면 이 자리에 보여 드립니다.</p>
        </div>
      ) : (
        <div className={styles.sections}>
          <section className={styles.section} aria-labelledby="uncategorized-keywords">
            <h3 id="uncategorized-keywords" className={styles.heading}>
              키워드 목록 <span className={`num ${styles.count}`}>{keywords.length}</span>
            </h3>
            <div role="group" aria-label="미분류 키워드" className={`chip-group ${styles.keywords}`}>
              {keywords.map(({ rank, slot }) => (
                <button
                  key={slot.key}
                  type="button"
                  className={`chip ${styles.keyword}`}
                  aria-pressed={slot.key === selected?.slot.key}
                  aria-label={`${rank}위 ${slot.keyword}, 링크 ${slot.links.length}개`}
                  onClick={() => setSelectedKey(slot.key)}
                >
                  <span className={`num ${styles.rank}`}>{rank}</span>
                  <span className={styles.divider} aria-hidden="true" />
                  <span>{slot.keyword}</span>
                </button>
              ))}
            </div>
          </section>

          {selected && (
            <section className={styles.section} aria-labelledby="uncategorized-links">
              <h3 id="uncategorized-links" className={styles.heading}>
                링크 목록
                <span className={styles.headingSub}>
                  {selected.rank}위 {selected.slot.keyword} ·{" "}
                  <span className="num">{selected.slot.links.length}</span>개
                </span>
              </h3>
              {selected.slot.links.length === 0 ? (
                <p className={`panel ${styles.noLinks}`}>이 키워드에 연결된 링크가 없습니다.</p>
              ) : (
                // 저장하는 동안에는 고칠 수 없게 한다. 저장이 끝나면 서버의 결과로 다시 그린다
                <div className="table-wrap" inert={saving} aria-busy={saving || undefined}>
                  <table className={`table ${styles.table}`}>
                    <colgroup>
                      <col className={styles.colOrder} />
                      <col className={styles.colThumb} />
                      <col />
                      <col className={styles.colUrl} />
                      <col className={styles.colManage} />
                    </colgroup>
                    <thead>
                      <tr>
                        <th scope="col">#</th>
                        <th scope="col">썸네일</th>
                        <th scope="col">제목</th>
                        <th scope="col">주소</th>
                        <th scope="col">관리</th>
                      </tr>
                    </thead>
                    <tbody>
                      {selected.slot.links.map((link, index) => (
                        <LinkTableRow
                          key={link.key}
                          order={index + 1}
                          link={link}
                          appliedLink={appliedLinks.get(link.key)}
                          error={errors[link.key] ?? null}
                          saving={savingKeys.has(link.key)}
                          onEdit={(patch) => {
                            if ("url" in patch) {
                              setError(link.key, null);
                            }
                            change(patchLink(slots, link.key, patch));
                          }}
                          onApply={() => applyLink(selected.slot, link)}
                          onClearThumbnail={() => {
                            setError(link.key, null);
                            change(patchLink(slots, link.key, { thumbnailUrl: null }));
                          }}
                          onPickThumbnail={(file) => {
                            const fileError = thumbnailFileError(file);
                            if (fileError) {
                              setError(link.key, fileError);
                              return;
                            }
                            setError(link.key, null);
                            change(patchLink(slots, link.key, { thumbnailUrl: onPreview(file) }));
                          }}
                        />
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
            </section>
          )}
        </div>
      )}
    </div>
  );
}

type LinkTableRowProps = {
  /** 목록 안의 순서(1부터) */
  order: number;
  /** 편집 중인 값 */
  link: BoardLink;
  /** 마지막으로 적용한 값. 없으면 아직 적용한 적 없는 링크다 */
  appliedLink: BoardLink | undefined;
  /** 주소 오류(한 줄 적용이나 일괄 적용에서 나온 것)나 저장 실패 */
  error: string | null;
  /** 체크 버튼으로 이 줄을 저장하는 중인지 */
  saving: boolean;
  onEdit: (patch: Partial<BoardLink>) => void;
  onApply: () => void;
  onClearThumbnail: () => void;
  onPickThumbnail: (file: File) => void;
};

// 링크 목록의 한 줄: 순서 · 썸네일 · 제목 입력칸 · 주소 입력칸 · 관리(적용 · 썸네일 바꾸기 · 썸네일 지우기 · 원본 열기).
// 입력칸의 값과 썸네일 바꾸기·지우기는 편집 중인 판에 바로 들어간다. 적용한 값과 다르면 체크 버튼이 짙게 바뀐다.
// 체크 버튼(또는 입력칸에서 Enter)은 이 줄만 저장한다. 썸네일을 지우고 저장하면 서버가 저장한 파일도 지운다.
function LinkTableRow({
  order,
  link,
  appliedLink,
  error,
  saving,
  onEdit,
  onApply,
  onClearThumbnail,
  onPickThumbnail,
}: LinkTableRowProps) {
  const fileInputRef = useRef<HTMLInputElement>(null);
  const errorId = `uncategorized-link-${link.key}-error`;
  // 제목은 게시물 캡션 전체라 줄바꿈이 섞여 있다. 한 줄 입력칸에 맞게 줄바꿈을 빈칸으로 바꿔 보인다
  const title = singleLine(link.title);
  const name = singleLine(appliedLink?.title ?? link.title) || "제목 없음";
  const changed = linkChanged(link, appliedLink);

  // 입력칸에서 Enter를 누르면 이 줄을 적용한다(표의 줄은 <form>으로 감쌀 수 없어서 직접 받는다)
  function applyOnEnter(event: KeyboardEvent<HTMLInputElement>) {
    if (event.key === "Enter" && !event.nativeEvent.isComposing) {
      event.preventDefault();
      if (changed && !saving) {
        onApply();
      }
    }
  }

  return (
    <tr>
      <td className={`num ${styles.order}`}>{order}</td>
      <td>
        {/* 썸네일이 바뀌면 불러오기 실패 표시도 새로 판단하게 key로 다시 만든다 */}
        <Thumbnail key={link.thumbnailUrl} src={link.thumbnailUrl} />
      </td>
      <td>
        <input
          type="text"
          className="input input-sm"
          aria-label={`링크 제목: ${name}`}
          placeholder="제목"
          maxLength={LINK_TITLE_MAX_LENGTH}
          value={title}
          // 저장하는 동안 고친 글자는 저장이 끝나면 서버의 값으로 덮이므로 막아 둔다
          readOnly={saving}
          onChange={(event) => onEdit({ title: event.target.value })}
          onKeyDown={applyOnEnter}
        />
      </td>
      <td>
        <input
          type="url"
          className={`input input-sm ${styles.urlInput}`}
          aria-label={`링크 주소: ${name}`}
          placeholder="https://"
          maxLength={LINK_URL_MAX_LENGTH}
          value={link.url}
          readOnly={saving}
          aria-invalid={Boolean(error)}
          aria-describedby={error ? errorId : undefined}
          onChange={(event) => onEdit({ url: event.target.value })}
          onKeyDown={applyOnEnter}
        />
        {error && (
          <span id={errorId} role="alert" className={`field-error ${styles.error}`}>
            {error}
          </span>
        )}
      </td>
      <td>
        <div className={styles.actions}>
          <button
            type="button"
            className={`btn btn-sm btn-icon ${changed ? "btn-primary" : "btn-secondary"}`}
            aria-label={`링크 적용: ${name}`}
            title={saving ? "저장 중" : changed ? "이 링크에 적용" : "고친 내용이 없습니다"}
            disabled={!changed || saving}
            aria-busy={saving || undefined}
            onClick={onApply}
          >
            <Icon name="check" size={16} strokeWidth={2} />
          </button>
          <button
            type="button"
            className="btn btn-sm btn-icon btn-ghost"
            aria-label={`썸네일 바꾸기: ${name}`}
            title="썸네일 바꾸기"
            disabled={saving}
            onClick={() => fileInputRef.current?.click()}
          >
            <Icon name="image" size={16} />
          </button>
          <button
            type="button"
            className="btn btn-sm btn-icon btn-ghost"
            aria-label={`썸네일 지우기: ${name}`}
            title={link.thumbnailUrl ? "썸네일 지우기" : "지울 썸네일이 없습니다"}
            disabled={!link.thumbnailUrl || saving}
            onClick={onClearThumbnail}
          >
            <Icon name="image-off" size={16} />
          </button>
          {/* 적용된 주소로 연다. 입력칸에서 고치는 중인 주소는 검사 전이라 링크로 쓰지 않는다 */}
          <a
            href={appliedLink?.url ?? link.url}
            target="_blank"
            rel="noopener noreferrer"
            className="btn btn-sm btn-icon btn-ghost"
            aria-label={`원본 열기: ${name}`}
            title="원본 열기"
          >
            <Icon name="external" size={16} />
          </a>
          <input
            ref={fileInputRef}
            type="file"
            accept={THUMBNAIL_TYPES.join(",")}
            hidden
            onChange={(event) => {
              const file = event.target.files?.[0];
              if (file) {
                onPickThumbnail(file);
              }
              // 같은 파일을 다시 골라도 change가 불리게 비운다
              event.target.value = "";
            }}
          />
        </div>
      </td>
    </tr>
  );
}

// 썸네일 주소가 없거나 불러오지 못하면 회색 면에 그림 아이콘을 보여 준다(편집판의 Thumbnail과 같다).
// 미분류는 썸네일 받아오기 대상이 아니라서 대개 그림이 없다
function Thumbnail({ src }: { src: string | null }) {
  const [failed, setFailed] = useState(false);

  return (
    <span className={`thumb ratio-16x9 ${styles.thumb}`}>
      {failed || !src ? (
        <Icon name="image" size={20} className={styles.thumbIcon} />
      ) : (
        // 저장한 파일(/images/thumbs/...), 예전 CDN 주소, 고른 파일의 미리보기(blob:)가 섞여 있어 next/image 대신 <img>를 쓴다
        // eslint-disable-next-line @next/next/no-img-element
        <img src={src} alt="" loading="lazy" referrerPolicy="no-referrer" onError={() => setFailed(true)} />
      )}
    </span>
  );
}

/** 2026-12-01T11:43:00 → 2026-12-01 11:43:00. 시간대 없는 시각이라 Date로 바꾸지 않고 글자만 바꾼다 */
function formatDateTime(value: string): string {
  return value.slice(0, 19).replace("T", " ");
}
