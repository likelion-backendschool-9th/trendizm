// 로그인 여부만 알고 싶은 /api/auth/me 요청에 붙이는 헤더(#267).
// 로그인 쿠키가 하나도 없으면 Next 서버(app/api/auth/me/route.ts)가 401 대신 200 null을 준다.
// 브라우저(lib/api/loginCheck.ts)와 Next 서버가 같이 쓰려고 따로 둔다.
export const OPTIONAL_AUTH_HEADER = "X-Auth-Optional";
