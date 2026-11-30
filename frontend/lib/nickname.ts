// 닉네임 형식. 백엔드 global/validation/NicknamePattern과 같은 규칙이다(서버도 다시 확인한다).
// 공백(전각 공백 U+3000 등 유니코드 공백 포함)과 보이지 않는 문자(폭 없는 공백, 한글 채움 문자 ㅤ 등)를 막는다.
const NICKNAME_PATTERN = /^[^\s\p{Z}\p{Cc}\p{Cf}ᅟᅠㅤﾠ⠀]+$/u;

export const NICKNAME_FORMAT_MESSAGE = "닉네임에는 공백이나 보이지 않는 문자를 넣을 수 없습니다.";

export function isValidNicknameFormat(nickname: string): boolean {
  return NICKNAME_PATTERN.test(nickname);
}
