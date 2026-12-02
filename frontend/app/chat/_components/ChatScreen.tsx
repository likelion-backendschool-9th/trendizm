"use client";

import { useSearchParams } from "next/navigation";
import { useEffect, useState } from "react";
import ChatPanel from "@/app/chat/_components/ChatPanel";
import styles from "@/app/chat/_components/ChatScreen.module.css";
import ConversationList from "@/app/chat/_components/ConversationList";
import { getConversations, type ChatAnswerResult, type ChatConversation } from "@/app/chat/_lib/chatApi";
import { nowInKorea } from "@/app/chat/_lib/format";
import { useBToast } from "@/components/BToast";

// 챗봇 화면의 틀: 왼쪽 대화 목록 + 오른쪽 대화. 어느 대화를 볼지는 주소(?id=)가 정한다.
// 대화 칸(ChatPanel)은 대화가 바뀌면 key로 새로 만든다. 그러면 만들던 답변도 함께 끊긴다.

const PAGE_SIZE = 20;

type ListState = "loading" | "ready" | "failed";

/** 주소의 id. 숫자가 아니면 새 대화로 본다 */
function parseId(value: string | null): number | null {
  const id = Number(value);
  return Number.isSafeInteger(id) && id > 0 ? id : null;
}

export default function ChatScreen() {
  const conversationId = parseId(useSearchParams().get("id"));
  const [toast, showToast] = useBToast();

  const [conversations, setConversations] = useState<ChatConversation[]>([]);
  const [hasMore, setHasMore] = useState(false);
  const [listState, setListState] = useState<ListState>("loading");
  /** 좁은 화면에서 대화 목록을 펼쳤는지. 넓은 화면에서는 늘 보여서 쓰지 않는다 */
  const [listOpen, setListOpen] = useState(false);

  /** 새 대화 칸의 번호. "새 대화"를 누를 때마다 올려서 빈 칸으로 다시 만든다 */
  const [newCount, setNewCount] = useState(0);
  /** 새 대화 칸에서 첫 답변을 저장해 id가 생긴 대화. 주소가 바뀌어도 같은 칸을 그대로 쓴다(다시 불러오지 않는다) */
  const [started, setStarted] = useState<{ id: number; key: string } | null>(null);
  const newKey = `new-${newCount}`;
  // 주소에 id가 들어온 뒤에 다음 새 대화 번호로 넘긴다. 저장할 때 바로 넘기면 주소가 바뀌기 전 잠깐 빈 칸으로 다시 만들어진다
  if (started?.key === newKey && started.id === conversationId) {
    setNewCount(newCount + 1);
  }
  const panelKey =
    conversationId === null ? newKey : started?.id === conversationId ? started.key : `conversation-${conversationId}`;

  useEffect(() => {
    let active = true;
    getConversations(0, PAGE_SIZE)
      .then((page) => {
        if (active) {
          // 불러오는 사이 첫 답변이 저장됐을 수 있어 덮어쓰지 않고 합친다
          setConversations((previous) => merge(previous, page.content));
          setHasMore(page.hasNext);
          setListState("ready");
        }
      })
      .catch(() => active && setListState("failed"));
    return () => {
      active = false;
    };
  }, []);

  /**
   * 지금 가진 개수로 다음 페이지를 정한다. 대화를 지우거나 새로 만들면 서버의 페이지가 밀리는데,
   * 이렇게 하면 빠지는 대화 없이 겹치기만 하고, 겹친 것은 합칠 때 걸러진다
   */
  async function loadMore() {
    setListState("loading");
    try {
      const page = await getConversations(Math.floor(conversations.length / PAGE_SIZE), PAGE_SIZE);
      setConversations((previous) => merge(previous, page.content));
      setHasMore(page.hasNext);
      setListState("ready");
    } catch {
      setListState("failed");
    }
  }

  function startNew() {
    setNewCount((count) => count + 1);
    setListOpen(false);
  }

  /** 답변이 저장되면 그 대화를 목록 맨 위로 올린다. 새 대화였으면 주소에 id를 넣는다 */
  function handleSaved(result: ChatAnswerResult) {
    const { conversationId: id, title } = result;
    setConversations((previous) => [
      { id, title, lastMessageAt: nowInKorea() },
      ...previous.filter((item) => item.id !== id),
    ]);
    if (conversationId === null) {
      setStarted({ id, key: newKey });
      window.history.replaceState(null, "", `/chat?id=${id}`);
    }
  }

  function handleDeleted(id: number) {
    setConversations((previous) => previous.filter((item) => item.id !== id));
    showToast("대화를 삭제했어요");
    startNew();
    window.history.replaceState(null, "", "/chat");
  }

  return (
    <div className={styles.chat} data-list-open={listOpen ? "" : undefined}>
      <ConversationList
        conversations={conversations}
        currentId={conversationId}
        state={listState}
        hasMore={hasMore}
        onLoadMore={loadMore}
        onNew={startNew}
        onClose={() => setListOpen(false)}
      />
      <ChatPanel
        key={panelKey}
        conversationId={conversationId}
        onSaved={handleSaved}
        onDeleted={handleDeleted}
        onOpenList={() => setListOpen(true)}
      />
      {toast}
    </div>
  );
}

/** 이미 있는 대화는 두고 없는 것만 뒤에 붙인 뒤, 최신순으로 맞춘다 */
function merge(previous: ChatConversation[], loaded: ChatConversation[]): ChatConversation[] {
  const known = new Set(previous.map((item) => item.id));
  return [...previous, ...loaded.filter((item) => !known.has(item.id))].sort((a, b) =>
    b.lastMessageAt.localeCompare(a.lastMessageAt),
  );
}
