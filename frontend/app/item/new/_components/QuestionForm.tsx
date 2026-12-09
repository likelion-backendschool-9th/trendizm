"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useEffect, useState, type FormEvent } from "react";
import { ITEM_CATEGORIES } from "@/app/item/_lib/categories";
import styles from "@/app/item/new/_components/QuestionForm.module.css";
import type { ItemQuestion } from "@/app/item/_lib/types";
import { apiFetch } from "@/lib/api/client";
import { ApiError } from "@/lib/api/types";

// 질문 글 작성 폼. POST /api/items (소분류 slug만 보내면 대분류는 서버가 정한다)
// 쓰다가 로그인이 풀려 내용을 잃지 않게, 처음 열 때 로그인 여부를 먼저 확인한다.
// '찾는 조건'(스타일·색상·느낌·재질)은 선택이고 각 30자까지다. 비우면 보내지 않아 저장되지 않는다.
/** 찾는 조건 칸. name은 요청 필드 이름(wantedStyle 등)이다 */
const CONDITION_FIELDS = [
  { name: "wantedStyle", label: "스타일", placeholder: "예: 세련된" },
  { name: "wantedColor", label: "색상", placeholder: "예: 화이트" },
  { name: "wantedFeel", label: "느낌", placeholder: "예: 따뜻한" },
  { name: "wantedMaterial", label: "재질", placeholder: "예: 폭신폭신한" },
] as const;

export default function QuestionForm() {
  const router = useRouter();
  const [categorySlug, setCategorySlug] = useState(ITEM_CATEGORIES[0].slug);
  const [error, setError] = useState<ApiError | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const category =
    ITEM_CATEGORIES.find((candidate) => candidate.slug === categorySlug) ?? ITEM_CATEGORIES[0];

  useEffect(() => {
    // 로그인하지 않았으면 apiFetch가 로그인 화면(/login?next=/item/new)으로 보낸다
    apiFetch("/api/auth/me").catch(() => {});
  }, []);

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const formElement = event.currentTarget;
    const form = new FormData(formElement);
    setSubmitting(true);
    setError(null);
    try {
      const created = await apiFetch<ItemQuestion>("/api/items", {
        method: "POST",
        body: {
          subcategory: String(form.get("subcategory") ?? ""),
          title: String(form.get("title") ?? "").trim(),
          content: String(form.get("content") ?? "").trim(),
          ...Object.fromEntries(
            CONDITION_FIELDS.map(({ name }) => [name, String(form.get(name) ?? "").trim()]).filter(
              ([, value]) => value !== "",
            ),
          ),
        },
      });
      // Next가 이 페이지 상태를 기억해 두므로, 다시 "질문하기"로 들어왔을 때 빈 폼이 보이도록 초기화한다
      formElement.reset();
      setCategorySlug(ITEM_CATEGORIES[0].slug);
      setSubmitting(false);
      router.push(`/item/${created.id}`);
    } catch (caught) {
      if (caught instanceof ApiError && caught.status !== 401) {
        setError(caught);
      }
      setSubmitting(false);
    }
  }

  return (
    <form onSubmit={submit} className="b-formcol">
      {error && error.errors.length === 0 && (
        <p role="alert" className="b-note b-note-err">
          {error.message}
        </p>
      )}
      <div className={styles.pair}>
        <label className="b-field">
          <span className="b-lab">대분류</span>
          <select
            value={categorySlug}
            onChange={(event) => setCategorySlug(event.target.value)}
            className="b-select"
          >
            {ITEM_CATEGORIES.map((candidate) => (
              <option key={candidate.slug} value={candidate.slug}>
                {candidate.name}
              </option>
            ))}
          </select>
        </label>
        <label className="b-field">
          <span className="b-lab">소분류</span>
          {/* 대분류가 바뀌면 소분류 첫 항목부터 다시 고르도록 key로 새로 그린다 */}
          <select key={category.slug} name="subcategory" className="b-select">
            {category.subcategories.map((subcategory) => (
              <option key={subcategory.slug} value={subcategory.slug}>
                {subcategory.name}
              </option>
            ))}
          </select>
        </label>
      </div>
      <label className="b-field">
        <span className="b-lab">제목</span>
        <input
          name="title"
          required
          maxLength={100}
          placeholder="예: 편하면서 예쁜 운동화 추천해 주세요"
          aria-invalid={error?.fieldMessage("title") ? true : undefined}
          className="b-input"
        />
        {error?.fieldMessage("title") && <span className="b-err">{error.fieldMessage("title")}</span>}
      </label>
      <label className="b-field">
        <span className="b-lab">내용</span>
        <textarea
          name="content"
          required
          maxLength={5000}
          rows={8}
          placeholder="원하는 스타일, 색상, 가격대 등을 적어 주세요"
          aria-invalid={error?.fieldMessage("content") ? true : undefined}
          className={`b-textarea ${styles.content}`}
        />
        {error?.fieldMessage("content") && <span className="b-err">{error.fieldMessage("content")}</span>}
      </label>
      <fieldset className={styles.conditions}>
        <legend className={`b-lab ${styles.conditionsTitle}`}>
          찾는 조건 <span className="b-mut b-fw-normal">(선택)</span>
        </legend>
        <p className="b-hint">원하는 조건이 있으면 적어 주세요. 적은 칸만 질문 상세에 보여요.</p>
        <div className={styles.pair}>
          {CONDITION_FIELDS.map((field) => (
            <label key={field.name} className="b-field">
              <span className={`b-lab ${styles.conditionLabel}`}>{field.label}</span>
              <input
                name={field.name}
                maxLength={30}
                placeholder={field.placeholder}
                aria-invalid={error?.fieldMessage(field.name) ? true : undefined}
                className="b-input"
              />
              {error?.fieldMessage(field.name) && <span className="b-err">{error.fieldMessage(field.name)}</span>}
            </label>
          ))}
        </div>
      </fieldset>
      <div className={styles.actions}>
        <Link href="/item" className="b-btn b-btn-sec">
          취소
        </Link>
        <button type="submit" disabled={submitting} className="b-btn b-btn-pri">
          {submitting ? "등록 중..." : "등록하기"}
        </button>
      </div>
    </form>
  );
}
