"use client";

import { useState, type FormEvent } from "react";
import styles from "@/app/item/[id]/_components/RecommendForm.module.css";
import { apiFetch } from "@/lib/api/client";
import { ApiError } from "@/lib/api/types";

type RecommendFormProps = {
  questionId: number;
  /** 등록에 성공하면 부른다 */
  onDone: () => void;
  /** "취소"를 누르면 부른다(폼을 접는다) */
  onCancel: () => void;
};

const FIELDS = [
  { name: "title", label: "아이템 이름", required: true, placeholder: "예: 포근 니트 양말" },
  { name: "seller", label: "판매처", required: false, placeholder: "예: 무신사" },
  { name: "price", label: "가격(원)", required: false, placeholder: "예: 12000" },
  { name: "tags", label: "태그", required: false, placeholder: "쉼표로 구분. 예: 화이트, 폭신한 재질" },
  { name: "imageUrl", label: "이미지 주소", required: false, placeholder: "https://..." },
  { name: "linkUrl", label: "상품 링크", required: false, placeholder: "https://..." },
] as const;

const AD_DISCLOSURES = [
  { slug: "self-paid", label: "내돈내산" },
  { slug: "ad", label: "광고·협찬" },
  { slug: "none", label: "해당 없음" },
] as const;

// 추천 아이템 등록 폼. POST /api/items/{id}/recommendations
// 입력값 오류(400 INVALID_INPUT)는 칸 아래에, 그 밖의 오류는 폼 위에 보여 준다.
// 광고 표시는 꼭 골라야 한다. 고르지 않으면 브라우저가 막고, 고른 값은 잠긴 카드에도 태그로 보인다(AdDisclosureTag.tsx).
export default function RecommendForm({ questionId, onDone, onCancel }: RecommendFormProps) {
  const [error, setError] = useState<ApiError | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const [priceError, setPriceError] = useState<string | null>(null);

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const text = (name: string) => String(form.get(name) ?? "").trim();
    // "12,000원"처럼 써도 받는다. 그 밖에 숫자가 아닌 글자가 있으면 보내지 않고 알린다
    const price = text("price").replace(/[,\s원]/g, "");
    if (price && !/^\d+$/.test(price)) {
      setPriceError("가격은 숫자로 입력해 주세요. 예: 12000");
      return;
    }

    setPriceError(null);
    setSubmitting(true);
    setError(null);
    try {
      await apiFetch(`/api/items/${questionId}/recommendations`, {
        method: "POST",
        body: {
          title: text("title"),
          seller: text("seller") || null,
          price: price ? Number(price) : null,
          tags: text("tags")
            .split(",")
            .map((tag) => tag.trim())
            .filter(Boolean),
          description: text("description"),
          imageUrl: text("imageUrl") || null,
          linkUrl: text("linkUrl") || null,
          adDisclosure: text("adDisclosure"),
        },
      });
      onDone();
    } catch (caught) {
      if (caught instanceof ApiError && caught.status !== 401) {
        setError(caught);
      }
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <form onSubmit={submit} className={styles.form}>
      <b>추천 아이템 등록</b>
      {error && error.errors.length === 0 && (
        <p role="alert" className="b-note b-note-err">
          {error.message}
        </p>
      )}
      <div className={styles.grid}>
        {FIELDS.map((field) => (
          <Field
            key={field.name}
            {...field}
            message={
              field.name === "price" && priceError ? priceError : error?.fieldMessage(field.name)
            }
            inputMode={field.name === "price" ? "numeric" : undefined}
          />
        ))}
      </div>
      <label className="b-field">
        <span className="b-lab">
          설명 <span className="b-req">*</span>
        </span>
        <textarea
          name="description"
          required
          maxLength={2000}
          rows={4}
          placeholder="어떤 점이 질문과 잘 맞는지 알려 주세요"
          aria-invalid={error?.fieldMessage("description") ? true : undefined}
          className="b-textarea"
        />
        {error?.fieldMessage("description") ? (
          <span className="b-err">{error.fieldMessage("description")}</span>
        ) : (
          <span className="b-hint">
            등록한 아이템은 다른 사람에게 잠긴 상태로 보이고, 누가 열 때마다 100P가 쌓여요.
          </span>
        )}
      </label>
      <fieldset className="b-field">
        <legend className={`b-lab ${styles.legend}`}>
          광고 표시 <span className="b-req">*</span>
        </legend>
        <div className="b-optg">
          {AD_DISCLOSURES.map((option) => (
            <label key={option.slug} className={`b-opt ${styles.opt}`}>
              <input type="radio" name="adDisclosure" value={option.slug} required />
              {option.label}
            </label>
          ))}
        </div>
        {error?.fieldMessage("adDisclosure") ? (
          <span className="b-err">{error.fieldMessage("adDisclosure")}</span>
        ) : (
          <span className="b-hint">
            돈이나 제품을 받았다면 광고·협찬을 골라 주세요. 사실과 다르면 운영자가 추천을 숨길 수 있어요.
          </span>
        )}
      </fieldset>
      <div className={styles.actions}>
        <button type="button" onClick={onCancel} className="b-btn b-btn-sec">
          취소
        </button>
        <button type="submit" disabled={submitting} className="b-btn b-btn-pri">
          {submitting ? "등록 중..." : "추천 등록"}
        </button>
      </div>
    </form>
  );
}

function Field({
  name,
  label,
  required,
  placeholder,
  message,
  inputMode,
}: {
  name: string;
  label: string;
  required: boolean;
  placeholder: string;
  message?: string;
  inputMode?: "numeric";
}) {
  return (
    <label className="b-field">
      <span className="b-lab">
        {label} {required && <span className="b-req">*</span>}
      </span>
      <input
        name={name}
        required={required}
        placeholder={placeholder}
        inputMode={inputMode}
        aria-invalid={message ? true : undefined}
        className={`b-input${inputMode === "numeric" ? " num" : ""}`}
      />
      {message && <span className="b-err">{message}</span>}
    </label>
  );
}
