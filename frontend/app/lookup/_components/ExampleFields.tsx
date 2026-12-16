"use client";

import styles from "@/app/lookup/_components/ExampleFields.module.css";

/** 예문 최대 개수와 하나의 최대 글자 수(백엔드 MemeInterpretationExamples와 같다) */
const MAX_EXAMPLES = 3;
const MAX_LENGTH = 50;

type ExampleFieldsProps = {
  /** 입력칸마다의 글. 빈 칸도 그대로 둔다(보낼 때 examplesToSend로 거른다) */
  examples: string[];
  /** 서버가 돌려준 examples 칸 오류 */
  error?: string | null;
  onChange: (examples: string[]) => void;
};

// 의견 예문 입력칸. 의견 작성 폼(OpinionWriteForm)과 수정 폼(OpinionEditForm)이 같이 쓴다.
// 칸마다 삭제 버튼이 있고, 3칸보다 적으면 "예문 추가"로 칸을 늘린다.
export default function ExampleFields({ examples, error, onChange }: ExampleFieldsProps) {
  return (
    <div className="field">
      <span className="field-label">예문 (선택)</span>
      <span className="field-hint">
        최대 {MAX_EXAMPLES}개, 각 {MAX_LENGTH}자
      </span>
      {examples.map((example, index) => (
        <div key={index} className={styles.row}>
          <input
            className="input"
            value={example}
            maxLength={MAX_LENGTH}
            placeholder="이 뜻이 쓰인 문장을 적어 주세요"
            aria-label={`예문 ${index + 1}`}
            aria-invalid={error ? true : undefined}
            onChange={(event) => onChange(examples.map((item, i) => (i === index ? event.target.value : item)))}
          />
          <button
            type="button"
            className="btn btn-secondary btn-sm"
            onClick={() => onChange(examples.filter((_, i) => i !== index))}
          >
            삭제
          </button>
        </div>
      ))}
      {examples.length < MAX_EXAMPLES && (
        <button type="button" className="btn btn-secondary btn-sm" onClick={() => onChange([...examples, ""])}>
          예문 추가
        </button>
      )}
      {error && (
        <span role="alert" className="field-error">
          {error}
        </span>
      )}
    </div>
  );
}

/** 보낼 예문: 앞뒤 공백을 지우고 빈 칸은 뺀다 */
export function examplesToSend(examples: string[]): string[] {
  return examples.map((example) => example.trim()).filter((example) => example.length > 0);
}
