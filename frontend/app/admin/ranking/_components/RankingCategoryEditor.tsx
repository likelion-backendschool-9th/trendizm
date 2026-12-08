"use client";

import { useId, useRef, useState, type DragEvent, type FormEvent, type KeyboardEvent } from "react";
import styles from "@/app/admin/ranking/_components/RankingCategoryEditor.module.css";
import { UNCATEGORIZED_SLUG, UNCATEGORIZED_TITLE } from "@/app/admin/ranking/_lib/types";
import type { RankingCategory, RankingPlatform, RankingTabs } from "@/app/ranking/_lib/types";
import Icon from "@/components/Icon";
import Modal from "@/components/Modal";
import { apiFetch } from "@/lib/api/client";
import { ApiError } from "@/lib/api/types";

/** 주소 이름(slug) 규칙. 백엔드 SaveRankingCategoriesRequest.Item.slug와 같다 */
const SLUG_PATTERN = /^[a-z0-9]+(-[a-z0-9]+)*$/;
const MAX_LENGTH = 30;

type RankingCategoryEditorProps = {
  onClose: () => void;
  platform: RankingPlatform;
  /** 그 플랫폼의 카테고리(관리자 탭 순서, 미분류는 맨 뒤) */
  categories: RankingCategory[];
  /**
   * '적용'으로 서버에 반영한 뒤 바뀐 카테고리 목록을 알린다.
   * renamed는 slug를 바꾼 카테고리의 예전·새 slug다. 고르던 카테고리를 새 slug로 옮기는 데 쓴다
   */
  onApplied: (categories: RankingCategory[], renamed: { from: string; to: string }[]) => void;
};

/** 모달에서 고치는 카테고리 한 줄. id가 null이면 '적용'할 때 새로 만든다 */
type DraftItem = { key: string; id: number | null; slug: string; title: string };

/** 입력칸 두 개(이름, 주소 이름)의 값 */
type Draft = { title: string; slug: string };

/** 입력칸 아래에 띄울 오류. 없으면 그 칸은 맞다 */
type DraftErrors = Partial<Record<keyof Draft, string>>;

// 관리자 · 플랫폼별 트렌드 순위 관리의 '카테고리 편집' 모달
// 고른 플랫폼의 카테고리를 추가하고, 이름·주소 이름(slug)을 고치고, 지우고, 순서를 바꾼다(끌어서 옮기기, 위·아래 버튼).
// 고친 내용은 모달 안에만 있다가, 아래쪽 '적용'을 누르면 한 번에 서버에 보낸다(PUT /api/admin/rankings/categories?platform=).
// 서버는 한 트랜잭션으로 반영해서, 하나라도 실패하면(예: 지운 카테고리에 순위가 있음) 아무것도 바뀌지 않고 모달도 그대로다.
// slug를 바꾸면 예전 화면 주소(/ranking/{platform}/{예전 slug})는 404가 되므로, 고치는 칸 아래에 경고문을 두고
// '적용'할 때 바뀌는 주소를 한 번 더 보여 주고 묻는다.
// 미분류는 늘 맨 뒤이고 고치거나 지울 수 없어서 버튼을 두지 않는다. 카테고리 개수에는 한도가 없다.
// 미분류가 없는 플랫폼은 그 자리에 '미분류 만들기'를 둔다. 누르면 적용할 때 이름 "미분류"로 만든다(createUncategorized).
// 수집 CSV의 미분류 줄은 이름이 "미분류"인 카테고리로 들어가서, 미분류가 없으면 그 줄은 건너뛴다.
// 부모는 모달을 열 때만 이 컴포넌트를 그려서, 열 때마다 서버의 목록에서 다시 시작한다.
// 확인 창은 편집 모달 안에 넣지 않고 옆에 둔다. 안에 넣으면 확인 창의 닫힘(close) 이벤트가 React 트리를 따라 편집 모달까지 올라가 같이 닫힌다
export default function RankingCategoryEditor({ onClose, platform, categories, onApplied }: RankingCategoryEditorProps) {
  const uncategorized = categories.find((category) => category.slug === UNCATEGORIZED_SLUG) ?? null;
  const original = categories.filter((category) => category.slug !== UNCATEGORIZED_SLUG);
  const originalById = new Map(original.map((category) => [category.id, category]));

  const [items, setItems] = useState<DraftItem[]>(() =>
    original.map((category) => ({ key: `id-${category.id}`, id: category.id, slug: category.slug, title: category.title })),
  );
  // 새로 추가한 줄의 key에 붙이는 번호
  const nextKey = useRef(0);

  // 고치는 중인 줄과 입력값. '확인'을 눌러야 줄에 들어간다
  const [editingKey, setEditingKey] = useState<string | null>(null);
  const [editDraft, setEditDraft] = useState<Draft>({ title: "", slug: "" });
  const [editErrors, setEditErrors] = useState<DraftErrors>({});
  // 추가 폼
  const [addDraft, setAddDraft] = useState<Draft>({ title: "", slug: "" });
  const [addErrors, setAddErrors] = useState<DraftErrors>({});
  // 끌고 있는 줄과, 그 줄을 올려 둔 줄의 순서(0부터)
  const [dragIndex, setDragIndex] = useState<number | null>(null);
  const [overIndex, setOverIndex] = useState<number | null>(null);
  // 확인 창: 적용(주소가 바뀔 때), 닫기(적용하지 않은 변경이 있을 때)
  const [confirmingApply, setConfirmingApply] = useState(false);
  const [confirmingDiscard, setConfirmingDiscard] = useState(false);
  // Esc로 편집 모달이 먼저 닫힌 뒤 '계속 편집'을 고르면, 편집 모달을 다시 그려 연다
  const [openCount, setOpenCount] = useState(0);
  // 미분류가 없는 플랫폼에서 '미분류 만들기'를 눌렀는지. 적용할 때 만든다
  const [creatingUncategorized, setCreatingUncategorized] = useState(false);
  const [busy, setBusy] = useState(false);
  // 모달 위쪽의 안내(적용 실패 등)
  const [error, setError] = useState<string | null>(null);

  const formId = useId();

  const removed = original.filter((category) => !items.some((item) => item.id === category.id));
  const renamed = items.flatMap((item) => {
    const before = item.id === null ? undefined : originalById.get(item.id);
    return before && before.slug !== item.slug ? [{ from: before.slug, to: item.slug }] : [];
  });
  // 다른 카테고리가 쓸 수 없는 이름: 있는 미분류의 이름, 또는 만들 미분류의 이름
  const reservedTitle = uncategorized?.title ?? (creatingUncategorized ? UNCATEGORIZED_TITLE : null);
  const dirty =
    creatingUncategorized ||
    items.length !== original.length ||
    items.some((item, index) => {
      const before = original[index];
      return item.id !== before.id || item.slug !== before.slug || item.title !== before.title;
    });

  function requestClose() {
    if (dirty && !busy) {
      setConfirmingDiscard(true);
      return;
    }
    onClose();
  }

  function keepEditing() {
    setConfirmingDiscard(false);
    setOpenCount((count) => count + 1);
  }

  function startEdit(item: DraftItem) {
    setEditingKey(item.key);
    setEditDraft({ title: item.title, slug: item.slug });
    setEditErrors({});
  }

  function confirmEdit(item: DraftItem) {
    const errors = validate(editDraft, items, reservedTitle, item.key);
    setEditErrors(errors);
    if (Object.keys(errors).length > 0) {
      return;
    }
    setItems((prev) =>
      prev.map((current) =>
        current.key === item.key ? { ...current, slug: editDraft.slug, title: editDraft.title.trim() } : current,
      ),
    );
    setEditingKey(null);
    setError(null);
  }

  function submitAdd(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const errors = validate(addDraft, items, reservedTitle, null);
    setAddErrors(errors);
    if (Object.keys(errors).length > 0) {
      return;
    }
    nextKey.current += 1;
    setItems((prev) => [
      ...prev,
      { key: `new-${nextKey.current}`, id: null, slug: addDraft.slug, title: addDraft.title.trim() },
    ]);
    setAddDraft({ title: "", slug: "" });
    setError(null);
  }

  function remove(item: DraftItem) {
    setItems((prev) => prev.filter((current) => current.key !== item.key));
    if (editingKey === item.key) {
      setEditingKey(null);
    }
    setError(null);
  }

  /** 지우기로 뺀 카테고리를 목록 맨 뒤로 되살린다. 그 사이 같은 slug·이름을 다른 줄이 쓰면 되살리지 않는다 */
  function restore(category: RankingCategory) {
    const errors = validate({ slug: category.slug, title: category.title }, items, reservedTitle, null);
    if (Object.keys(errors).length > 0) {
      setError(`'${category.title}'와(과) 같은 이름이나 주소 이름을 다른 카테고리가 쓰고 있어 되살릴 수 없습니다.`);
      return;
    }
    setItems((prev) => [...prev, { key: `id-${category.id}`, id: category.id, slug: category.slug, title: category.title }]);
    setError(null);
  }

  function startCreatingUncategorized() {
    if (items.some((item) => item.title === UNCATEGORIZED_TITLE)) {
      setError(`'${UNCATEGORIZED_TITLE}'라는 이름을 다른 카테고리가 쓰고 있어 미분류를 만들 수 없습니다. 그 카테고리의 이름을 먼저 바꿔 주세요.`);
      return;
    }
    setCreatingUncategorized(true);
    setError(null);
  }

  function move(from: number, to: number) {
    if (from === to || to < 0 || to >= items.length) {
      return;
    }
    setItems((prev) => {
      const next = [...prev];
      const [moved] = next.splice(from, 1);
      next.splice(to, 0, moved);
      return next;
    });
  }

  function drop(index: number) {
    if (dragIndex !== null) {
      move(dragIndex, index);
    }
    setDragIndex(null);
    setOverIndex(null);
  }

  function requestApply() {
    if (editingKey !== null) {
      setError("고치던 카테고리의 '확인'이나 '취소'를 먼저 눌러 주세요.");
      return;
    }
    if (renamed.length > 0) {
      // 예전 주소가 404가 되므로 한 번 더 묻는다
      setConfirmingApply(true);
      return;
    }
    void apply();
  }

  async function apply() {
    setBusy(true);
    setError(null);
    try {
      const query = new URLSearchParams({ platform: platform.slug });
      const next = await apiFetch<RankingTabs>(`/api/admin/rankings/categories?${query}`, {
        method: "PUT",
        body: {
          categories: items.map((item) => ({ id: item.id, slug: item.slug, title: item.title })),
          createUncategorized: creatingUncategorized,
        },
      });
      onApplied(next.categories, renamed);
      onClose();
    } catch (caught) {
      setError(caught instanceof ApiError ? apiErrorMessage(caught) : "카테고리를 적용하지 못했습니다.");
    } finally {
      setBusy(false);
    }
  }

  return (
    <>
      <Modal
        key={openCount}
        open
        onClose={requestClose}
        title={`${platform.label} 카테고리 편집`}
        actions={
          <>
            <button type="button" className="btn btn-secondary" disabled={busy} onClick={requestClose}>
              취소
            </button>
            <button type="button" className="btn btn-primary" disabled={busy || !dirty} onClick={requestApply}>
              <Icon name="check" size={16} />
              {busy ? "적용하는 중" : "적용"}
            </button>
          </>
        }
      >
        <div className={styles.body}>
          <p className={styles.desc}>
            고친 내용은 &lsquo;적용&rsquo;을 눌러야 서버에 반영됩니다. 순서는 사용자 화면의 카테고리 탭 순서이고, 손잡이를
            끌어서 옮길 수 있습니다.
          </p>

          {error && (
            <div role="alert" className="notice notice-danger">
              <Icon name="alert" size={16} className={styles.noticeIcon} />
              <span>{error}</span>
            </div>
          )}

          <ol className={styles.list} aria-label={`${platform.label} 카테고리`}>
            {items.map((item, index) => {
              const before = item.id === null ? undefined : originalById.get(item.id);
              const changed = before !== undefined && (before.slug !== item.slug || before.title !== item.title);
              return editingKey === item.key ? (
                <li key={item.key} className={styles.editing}>
                  <DraftFields
                    idPrefix={`${formId}-edit-${item.key}`}
                    platformSlug={platform.slug}
                    draft={editDraft}
                    errors={editErrors}
                    // 서버에 있는 카테고리면 서버의 slug를 바꿀 때 경고한다. 아직 적용하지 않은 새 줄은 예전 주소가 없다
                    originalSlug={before?.slug ?? null}
                    disabled={busy}
                    onChange={setEditDraft}
                    onEnter={() => confirmEdit(item)}
                  />
                  <div className={styles.editActions}>
                    <button
                      type="button"
                      className="btn btn-sm btn-secondary"
                      onClick={() => {
                        setEditingKey(null);
                        setEditErrors({});
                      }}
                    >
                      취소
                    </button>
                    <button type="button" className="btn btn-sm btn-primary" onClick={() => confirmEdit(item)}>
                      확인
                    </button>
                  </div>
                </li>
              ) : (
                <li
                  key={item.key}
                  className={styles.row}
                  data-dragging={dragIndex === index ? "" : undefined}
                  // 놓으면 끼워질 자리. 아래로 옮기면 이 줄 다음, 위로 옮기면 이 줄 앞이다
                  data-drop={
                    dragIndex !== null && overIndex === index && dragIndex !== index
                      ? dragIndex < index
                        ? "after"
                        : "before"
                      : undefined
                  }
                  onDragOver={(event) => {
                    if (dragIndex === null) {
                      return;
                    }
                    event.preventDefault();
                    event.dataTransfer.dropEffect = "move";
                    if (overIndex !== index) {
                      setOverIndex(index);
                    }
                  }}
                  onDrop={(event) => {
                    if (dragIndex === null) {
                      return;
                    }
                    event.preventDefault();
                    drop(index);
                  }}
                >
                  {/* 줄 전체가 아니라 손잡이만 끌 수 있게 한다(편집판 RankingBoardEditor와 같다) */}
                  <span
                    className={styles.grip}
                    draggable={!busy}
                    title="끌어서 순서 옮기기"
                    onDragStart={(event: DragEvent<HTMLSpanElement>) => {
                      event.dataTransfer.effectAllowed = "move";
                      // 파이어폭스는 자료가 없으면 끌기를 시작하지 않는다
                      event.dataTransfer.setData("text/plain", item.slug);
                      const row = event.currentTarget.closest("li");
                      if (row) {
                        event.dataTransfer.setDragImage(row, 16, 16);
                      }
                      setDragIndex(index);
                    }}
                    onDragEnd={() => {
                      setDragIndex(null);
                      setOverIndex(null);
                    }}
                  >
                    <Icon name="grip" size={18} />
                  </span>
                  <span className={styles.order}>{index + 1}</span>
                  <span className={styles.names}>
                    <span className={styles.title}>{item.title}</span>
                    <span className={styles.slug}>
                      {item.slug}
                      {item.id === null && <span className={styles.tag}>새로 추가</span>}
                      {changed && <span className={styles.tag}>바뀜</span>}
                    </span>
                  </span>
                  <span className={styles.actions}>
                    <button
                      type="button"
                      className="btn btn-ghost btn-icon btn-sm"
                      aria-label={`${item.title} 위로`}
                      disabled={busy || index === 0}
                      onClick={() => move(index, index - 1)}
                    >
                      <Icon name="chevron-up" size={16} />
                    </button>
                    <button
                      type="button"
                      className="btn btn-ghost btn-icon btn-sm"
                      aria-label={`${item.title} 아래로`}
                      disabled={busy || index === items.length - 1}
                      onClick={() => move(index, index + 1)}
                    >
                      <Icon name="chevron-down" size={16} />
                    </button>
                    <button
                      type="button"
                      className="btn btn-ghost btn-icon btn-sm"
                      aria-label={`${item.title} 고치기`}
                      disabled={busy}
                      onClick={() => startEdit(item)}
                    >
                      <Icon name="edit" size={16} />
                    </button>
                    <button
                      type="button"
                      className="btn btn-ghost btn-icon btn-sm"
                      aria-label={`${item.title} 지우기`}
                      disabled={busy}
                      onClick={() => remove(item)}
                    >
                      <Icon name="trash" size={16} />
                    </button>
                  </span>
                </li>
              );
            })}
            {uncategorized ? (
              <li className={`${styles.row} ${styles.locked}`}>
                <span className={styles.grip} aria-hidden="true" />
                <span className={styles.order}>
                  <Icon name="lock" size={14} />
                </span>
                <span className={styles.names}>
                  <span className={styles.title}>{uncategorized.title}</span>
                  <span className={styles.slug}>늘 맨 뒤 · 고치거나 지울 수 없음</span>
                </span>
              </li>
            ) : creatingUncategorized ? (
              <li className={`${styles.row} ${styles.locked}`}>
                <span className={styles.grip} aria-hidden="true" />
                <span className={styles.order}>
                  <Icon name="lock" size={14} />
                </span>
                <span className={styles.names}>
                  <span className={styles.title}>{UNCATEGORIZED_TITLE}</span>
                  <span className={styles.slug}>
                    {UNCATEGORIZED_SLUG}
                    <span className={styles.tag}>새로 추가</span>
                  </span>
                </span>
                <span className={styles.actions}>
                  <button
                    type="button"
                    className="btn btn-ghost btn-icon btn-sm"
                    aria-label="미분류 만들기 취소"
                    disabled={busy}
                    onClick={() => setCreatingUncategorized(false)}
                  >
                    <Icon name="trash" size={16} />
                  </button>
                </span>
              </li>
            ) : (
              <li className={`${styles.row} ${styles.locked}`}>
                <span className={styles.grip} aria-hidden="true" />
                <span className={styles.order}>
                  <Icon name="lock" size={14} />
                </span>
                <span className={styles.names}>
                  <span className={styles.title}>미분류 없음</span>
                  <span className={styles.slug}>CSV의 미분류 줄은 건너뜁니다</span>
                </span>
                <span className={styles.actions}>
                  <button type="button" className="btn btn-sm btn-secondary" disabled={busy} onClick={startCreatingUncategorized}>
                    <Icon name="plus" size={16} />
                    미분류 만들기
                  </button>
                </span>
              </li>
            )}
          </ol>
          {items.length === 0 && <p className={styles.empty}>아직 카테고리가 없습니다. 아래에서 추가해 주세요.</p>}

          {removed.length > 0 && (
            <div className={styles.removed}>
              <p className={styles.removedHeading}>적용하면 지워지는 카테고리</p>
              <ul className={styles.removedList}>
                {removed.map((category) => (
                  <li key={category.id} className={styles.removedRow}>
                    <span className={styles.names}>
                      <span className={styles.title}>{category.title}</span>
                      <span className={styles.slug}>{category.slug}</span>
                    </span>
                    <button
                      type="button"
                      className="btn btn-ghost btn-sm"
                      disabled={busy}
                      onClick={() => restore(category)}
                    >
                      되살리기
                    </button>
                  </li>
                ))}
              </ul>
              <p className={styles.removedHint}>저장된 순위가 있는 카테고리는 지울 수 없어서, 적용할 때 서버가 막습니다.</p>
            </div>
          )}

          <form className={styles.add} noValidate onSubmit={submitAdd}>
            <h3 className={styles.addHeading}>카테고리 추가</h3>
            <DraftFields
              idPrefix={`${formId}-add`}
              platformSlug={platform.slug}
              draft={addDraft}
              errors={addErrors}
              originalSlug={null}
              disabled={busy}
              onChange={setAddDraft}
            />
            <div className={styles.editActions}>
              <button type="submit" className="btn btn-sm btn-secondary" disabled={busy}>
                <Icon name="plus" size={16} />
                목록에 추가
              </button>
            </div>
          </form>
        </div>
      </Modal>

      <Modal
        open={confirmingApply}
        onClose={() => setConfirmingApply(false)}
        title="주소가 바뀌는데 적용할까요?"
        actions={
          <>
            <button type="button" className="btn btn-secondary" onClick={() => setConfirmingApply(false)}>
              취소
            </button>
            <button
              type="button"
              className="btn btn-danger"
              onClick={() => {
                setConfirmingApply(false);
                void apply();
              }}
            >
              적용
            </button>
          </>
        }
      >
        <p>아래 예전 주소는 더 이상 열리지 않고 404가 됩니다.</p>
        <ul className={styles.paths}>
          {renamed.map((change) => (
            <li key={change.from}>
              <code className={styles.path}>
                /ranking/{platform.slug}/{change.from}
              </code>{" "}
              →{" "}
              <code className={styles.path}>
                /ranking/{platform.slug}/{change.to}
              </code>
            </li>
          ))}
        </ul>
      </Modal>

      <Modal
        open={confirmingDiscard}
        onClose={keepEditing}
        title="적용하지 않은 변경을 버릴까요?"
        actions={
          <>
            <button type="button" className="btn btn-secondary" onClick={keepEditing}>
              계속 편집
            </button>
            <button type="button" className="btn btn-danger" onClick={onClose}>
              버리고 닫기
            </button>
          </>
        }
      >
        모달에서 고친 카테고리가 서버에 반영되지 않고 사라집니다.
      </Modal>
    </>
  );
}

type DraftFieldsProps = {
  idPrefix: string;
  platformSlug: string;
  draft: Draft;
  errors: DraftErrors;
  /** 서버에 있는 카테고리를 고칠 때 그 카테고리의 지금 slug. 추가 폼이나 아직 적용하지 않은 새 줄이면 null */
  originalSlug: string | null;
  disabled: boolean;
  onChange: (draft: Draft) => void;
  /** 입력칸에서 Enter를 눌렀을 때. 추가 폼은 form 제출로 처리해서 넘기지 않는다 */
  onEnter?: () => void;
};

/** 이름·주소 이름 입력칸 두 개. 서버에 있는 카테고리를 고칠 때는 주소 이름 아래에 404 경고문을 늘 보인다 */
function DraftFields({ idPrefix, platformSlug, draft, errors, originalSlug, disabled, onChange, onEnter }: DraftFieldsProps) {
  const titleId = `${idPrefix}-title`;
  const slugId = `${idPrefix}-slug`;
  const onKeyDown = onEnter
    ? (event: KeyboardEvent<HTMLInputElement>) => {
        if (event.key === "Enter" && !event.nativeEvent.isComposing) {
          event.preventDefault();
          onEnter();
        }
      }
    : undefined;

  return (
    <div className={styles.fields}>
      <div className="field">
        <label className={styles.label} htmlFor={titleId}>
          이름
        </label>
        <input
          id={titleId}
          className="input input-sm"
          value={draft.title}
          maxLength={MAX_LENGTH}
          placeholder="예: 챌린지"
          disabled={disabled}
          aria-invalid={errors.title ? "true" : undefined}
          aria-describedby={`${titleId}-hint`}
          onChange={(event) => onChange({ ...draft, title: event.target.value })}
          onKeyDown={onKeyDown}
        />
        {errors.title ? (
          <span id={`${titleId}-hint`} className="field-error">
            {errors.title}
          </span>
        ) : (
          <span id={`${titleId}-hint`} className="field-hint">
            탭에 보이는 이름이고, 순위 CSV의 category 값과 같아야 이 카테고리로 들어갑니다.
          </span>
        )}
      </div>
      <div className="field">
        <label className={styles.label} htmlFor={slugId}>
          주소 이름(slug)
        </label>
        <input
          id={slugId}
          className="input input-sm"
          value={draft.slug}
          maxLength={MAX_LENGTH}
          placeholder="예: challenge"
          autoCapitalize="none"
          spellCheck={false}
          disabled={disabled}
          aria-invalid={errors.slug ? "true" : undefined}
          aria-describedby={originalSlug !== null ? `${slugId}-hint ${slugId}-warn` : `${slugId}-hint`}
          onChange={(event) => onChange({ ...draft, slug: event.target.value })}
          onKeyDown={onKeyDown}
        />
        {errors.slug ? (
          <span id={`${slugId}-hint`} className="field-error">
            {errors.slug}
          </span>
        ) : (
          <span id={`${slugId}-hint`} className="field-hint">
            영문 소문자·숫자·하이픈(-). 주소: /ranking/{platformSlug}/{draft.slug || "slug"}
          </span>
        )}
        {originalSlug !== null && (
          <span id={`${slugId}-warn`} className={styles.warn}>
            <Icon name="alert" size={14} className={styles.noticeIcon} />
            <span>주소 이름을 바꾸면 예전 주소(/ranking/{platformSlug}/{originalSlug})는 열리지 않고 404가 됩니다.</span>
          </span>
        )}
      </div>
    </div>
  );
}

/** 줄에 넣기 전에 검사한다. 다른 줄(selfKey 제외)과, 미분류의 이름(reservedTitle)과 겹치는지도 본다 */
function validate(
  draft: Draft,
  items: DraftItem[],
  reservedTitle: string | null,
  selfKey: string | null,
): DraftErrors {
  const errors: DraftErrors = {};
  const title = draft.title.trim();
  const others = items.filter((item) => item.key !== selfKey);
  if (!title) {
    errors.title = "이름을 입력해 주세요.";
  } else if (title.length > MAX_LENGTH) {
    errors.title = `이름은 ${MAX_LENGTH}자 이하여야 합니다.`;
  } else if (others.some((item) => item.title === title) || reservedTitle === title) {
    errors.title = "같은 이름의 카테고리가 이미 있습니다.";
  }
  if (!draft.slug) {
    errors.slug = "주소 이름을 입력해 주세요.";
  } else if (!SLUG_PATTERN.test(draft.slug)) {
    errors.slug = "영문 소문자·숫자와 하이픈(-)만 쓸 수 있습니다. 예: k-pop";
  } else if (draft.slug.length > MAX_LENGTH) {
    errors.slug = `주소 이름은 ${MAX_LENGTH}자 이하여야 합니다.`;
  } else if (draft.slug === UNCATEGORIZED_SLUG) {
    errors.slug = "미분류의 주소 이름은 쓸 수 없습니다.";
  } else if (others.some((item) => item.slug === draft.slug)) {
    errors.slug = "같은 주소 이름의 카테고리가 이미 있습니다.";
  }
  return errors;
}

/** 적용 실패 안내. 입력 오류(400 INVALID_INPUT)면 칸별 이유를 붙인다 */
function apiErrorMessage(error: ApiError): string {
  const details = (error.errors ?? []).map((item) => item.message).filter(Boolean);
  return details.length > 0 ? `${error.message} ${details.join(" ")}` : error.message;
}
