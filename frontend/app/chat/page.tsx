import type { Metadata } from "next";
import ChatScreen from "@/app/chat/_components/ChatScreen";

// AI 챗봇. 등록된 밈 문서를 근거로 답하는 대화 화면이다. 와이어프레임에 없고, 팀이 정한 디자인 시안의 "AI 챗봇"을 따른다.
// - 대화는 회원마다 하나다. 들어오면 지난 대화가 이어서 열린다.
// - 로그인이 필요하다(proxy.ts의 matcher). 로그인 전 화면에서 여기로 오는 링크는 prefetch={false}로 둔다.
// - 메인과 밈 검색에서 쓴 질문은 _lib/pendingQuestion.ts로 넘겨받아 바로 보낸다.

export const metadata: Metadata = {
  title: "AI 챗봇",
};

export default function ChatPage() {
  return (
    <main className="b-page b-page-wide">
      <div className="b-wrap">
        <h1 className="sr-only">AI 챗봇</h1>
        <ChatScreen />
      </div>
    </main>
  );
}
