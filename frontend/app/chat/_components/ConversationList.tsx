import Link from "next/link";
import styles from "@/app/chat/_components/ChatScreen.module.css";
import type { ChatConversation } from "@/app/chat/_lib/chatApi";
import { groupByDate } from "@/app/chat/_lib/format";
import Icon from "@/components/Icon";

type ConversationListProps = {
  conversations: ChatConversation[];
  currentId: number | null;
  state: "loading" | "ready" | "failed";
  hasMore: boolean;
  onLoadMore: () => void;
  onNew: () => void;
  /** 좁은 화면에서 펼친 목록을 닫는다 */
  onClose: () => void;
};

/** 대화 목록. 900px 이하에서는 숨어 있다가 "목록" 버튼을 누르면 대화 칸을 덮는다 */
export default function ConversationList(props: ConversationListProps) {
  const { conversations, currentId, state, hasMore, onLoadMore, onNew, onClose } = props;

  return (
    <nav className={styles.list} aria-label="대화 목록">
      <div className={styles.listHead}>
        {/* 이미 새 대화면 주소가 그대로라서, 누를 때 부모가 칸을 비운다(onNew) */}
        <Link href="/chat" prefetch={false} scroll={false} className={`b-btn b-btn-pri b-btn-sm ${styles.new}`} onClick={onNew}>
          <Icon name="plus" size={16} /> 새 대화
        </Link>
        <button type="button" className={`b-ib b-ib-sm ${styles.closeList}`} aria-label="목록 닫기" onClick={onClose}>
          ✕
        </button>
      </div>

      {groupByDate(conversations).map((group) => (
        <section key={group.label}>
          <h2 className={styles.listLabel}>{group.label}</h2>
          <ul>
            {group.items.map((item) => (
              <li key={item.id}>
                <Link
                  href={`/chat?id=${item.id}`}
                  prefetch={false}
                  scroll={false}
                  aria-current={item.id === currentId ? "page" : undefined}
                  className={styles.conversation}
                  onClick={onClose}
                >
                  {item.title}
                </Link>
              </li>
            ))}
          </ul>
        </section>
      ))}

      {state === "loading" && (
        <div className="b-loading" role="status" aria-label="대화 목록을 불러오는 중">
          <i />
          <i />
          <i />
        </div>
      )}
      {state === "ready" && conversations.length === 0 && <p className={styles.listNote}>아직 나눈 대화가 없어요</p>}
      {state === "failed" && (
        <p className={styles.listNote} role="alert">
          대화 목록을 불러오지 못했어요
        </p>
      )}
      {(state === "failed" || (state === "ready" && hasMore)) && (
        <button type="button" className="b-btn b-btn-ghost b-btn-sm" onClick={onLoadMore}>
          {state === "failed" ? "다시 불러오기" : "더 보기"}
        </button>
      )}
    </nav>
  );
}
