// 사용자화 정보(가입 직후 추가정보, 마이페이지 사용자화 정보 수정)의 응답 타입과 저장해 둔 답 읽기.
// 가입 화면(app/signup/further)과 마이페이지(app/mypage/further)가 같이 쓴다. API: GET·PUT /api/members/me/further (#142)

export type FurtherOption = { id: number; label: string };

/** 백엔드 FurtherQuestionResponse */
export type FurtherQuestion = {
  /** 질문 이름. 예: "ageGroup" */
  code: string;
  title: string;
  /** 질문 아래의 조건 안내. 예: "최소 5개 이상 선택해주세요." */
  hint: string;
  /** true면 여러 개, false면 하나만 고른다 */
  multiple: boolean;
  /** "다음"으로 넘어가려면 골라야 하는 최소 개수. 건너뛰기는 언제든 할 수 있다 */
  min: number;
  options: FurtherOption[];
};

/** 백엔드 MembersMeFurtherResponse */
export type MemberFurther = { questions: FurtherQuestion[]; selectedOptionIds: number[] };

/** 질문 code → 고른 선택지 id들 */
export type Answers = Record<string, number[]>;

/** 저장해 둔 답(선택지 id 목록)을 질문별로 나눈다 */
export function toAnswers(further: MemberFurther): Answers {
  const selected = new Set(further.selectedOptionIds);
  return Object.fromEntries(
    further.questions.map((question) => [
      question.code,
      question.options.filter((option) => selected.has(option.id)).map((option) => option.id),
    ]),
  );
}

/**
 * 사용자화 정보가 쓰이는 곳 안내(#204). 정보를 받는 두 화면(가입 추가정보, 마이페이지 사용자화 정보)이 같은 문구를 보인다.
 * 평점 공통 특성(#198)은 여러 사람을 모아서만 보이고, 추천 아이템 카드(#202)에는 등록할 때의 연령대·성별이 그대로 남는다(나중에 바꿔도 이미 등록한 카드는 그대로)
 */
export const FURTHER_USAGE_NOTICE =
  "입력한 정보는 추천과 통계(예: 평점의 '주로 이런 사람들이 좋아했어요')에 쓰여요. 통계에는 여러 사람의 정보를 모아서만 보여 드려요. 추천 아이템을 등록하면 등록할 때의 연령대·성별이 추천 카드에 함께 보여요.";
