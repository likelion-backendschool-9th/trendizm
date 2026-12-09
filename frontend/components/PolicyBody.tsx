import styles from "@/components/PolicyBody.module.css";
import type { PolicyDocument } from "@/lib/policies";

// 정책 문서 본문(#213). 정책 화면(/terms 등, 기본 모양)과 회원가입 약관 "보기" 팝업(b 모양)이 같이 쓴다.
// 한 화면에 두 토큰 묶음을 섞지 않도록 색·글자 크기는 variant로 고른다(기본: --color-*, b: --b-*).
// 문서 제목은 화면(h1)이나 팝업 제목(h2)이 그리므로 여기서는 조항 제목부터(h2 아래 단계) 그린다.

type PolicyBodyProps = {
  document: PolicyDocument;
  variant?: "default" | "b";
  /** 조항 제목의 단계. 화면에서는 h2, 팝업 안에서는 h3 */
  headingLevel?: 2 | 3;
};

export default function PolicyBody({ document, variant = "default", headingLevel = 2 }: PolicyBodyProps) {
  const Heading = headingLevel === 2 ? "h2" : "h3";
  return (
    <div className={`${styles.body} ${variant === "b" ? styles.b : styles.default}`}>
      {document.sections.map((section) => (
        <section key={section.title} className={styles.section}>
          <Heading className={styles.title}>{section.title}</Heading>
          {section.paragraphs?.map((paragraph) => (
            <p key={paragraph}>{paragraph}</p>
          ))}
          {section.items && (
            <ul className={styles.list}>
              {section.items.map((item) => (
                <li key={item}>{item}</li>
              ))}
            </ul>
          )}
        </section>
      ))}
      <p className={styles.date}>시행일: {document.effectiveDate}</p>
    </div>
  );
}
