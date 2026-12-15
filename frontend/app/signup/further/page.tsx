import type { Metadata } from "next";
import FurtherFlow from "@/app/signup/further/_components/FurtherFlow";

// 회원가입 직후 추가정보 입력 (signup/further)
// 와이어프레임의 "대분류 안에 질문 여러 개" 형식 대신, 한 화면에 질문 하나씩 묻는 형식으로 새로 만들었다.
// 답은 주관식 없이 알약(칩)으로만 고른다. 질문마다 건너뛸 수 있고, 마지막 질문에서 "완료"를 누르면 가입 단계가 끝난다.
// 질문과 선택지는 백엔드 테이블에서 받고(GET /api/members/me/further), 화면 동작은 _components/FurtherFlow.tsx에 있다.

export const metadata: Metadata = {
  title: "추가 정보 입력",
};

export default function SignupFurtherPage() {
  return <FurtherFlow />;
}
