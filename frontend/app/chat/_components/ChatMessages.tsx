import Link from "next/link";
import { memo } from "react";
import styles from "@/app/chat/_components/ChatScreen.module.css";
import type { ChatSource } from "@/app/chat/_lib/chatApi";
import { platformOf } from "@/app/chat/_lib/format";
import { lookupHref } from "@/app/lookup/_lib/links";
import Icon from "@/components/Icon";
import Logo from "@/components/Logo";

// 답변 조각이 올 때마다 대화 칸 전체가 다시 그려진다. memo로 감싸 값이 그대로인 지난 메시지는 건너뛴다.

/** 내 질문: 오른쪽 말풍선 */
export const QuestionMessage = memo(function QuestionMessage({ content }: { content: string }) {
  return (
    <p className={styles.question}>
      <span className="sr-only">내 질문: </span>
      {content}
    </p>
  );
});

type AnswerMessageProps = {
  content: string;
  sources: ChatSource[];
  /** 등록된 문서를 쓰지 않은 답변 */
  ungrounded: boolean;
  /** 답변을 만드는 중. 글자가 없으면 문서를 찾는 중이다 */
  typing?: boolean;
};

/** AI 답변: 로고 + (근거 없음 표시) + 글 + 근거 문서 */
export const AnswerMessage = memo(function AnswerMessage({
  content,
  sources,
  ungrounded,
  typing = false,
}: AnswerMessageProps) {
  return (
    <div className={styles.answer}>
      <span className={styles.avatar} aria-hidden="true">
        <Logo variant="mark" size={18} />
      </span>
      <div className={styles.answerBody}>
        <span className="sr-only">AI 답변: </span>
        {ungrounded && (
          <span className={`b-tag b-tag-y ${styles.ungrounded}`}>
            <Icon name="alert" size={12} strokeWidth={2} /> 등록된 문서 없이 AI 일반 지식으로 답했어요
          </span>
        )}
        {typing && !content ? (
          <p className={`b-mut ${styles.typing}`}>관련 문서를 찾고 있어요 </p>
        ) : (
          <p className={`${styles.answerText} ${typing ? styles.typing : ""}`}>{content}</p>
        )}
        {sources.length > 0 && (
          <ul className={styles.sources} aria-label="근거 문서">
            {sources.map((source) => (
              <li key={`${source.target}-${source.targetId}`}>
                <SourceLink source={source} />
              </li>
            ))}
          </ul>
        )}
      </div>
    </div>
  );
});

/** 근거 문서. 누르면 검색 결과 화면에서 그 문서를 연다 */
function SourceLink({ source }: { source: ChatSource }) {
  const platform = platformOf(source.sourceUrl);
  return (
    <Link href={lookupHref(source.word, { meme: source.targetId })} className={styles.source}>
      {platform && (
        <span className="b-plat" data-platform={platform.slug}>
          {platform.label}
        </span>
      )}
      <span className="truncate">
        {source.word}
        {source.title && ` · ${source.title}`}
      </span>
      {source.warned && <span className="b-tag b-tag-y">주의</span>}
    </Link>
  );
}
