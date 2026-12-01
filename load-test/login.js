// 로그인 부하 테스트: 초당 로그인 요청을 5 → 20 → 40건으로 늘린다.
// 비밀번호 확인(BCrypt)은 일부러 느리게 만든 계산이라 CPU를 많이 쓴다. 초당 몇 건까지 버티는지 본다.
// 회원은 seed.sql의 loadtest0001~1000@load.test (비밀번호 password123)
// 백엔드는 로그인할 때마다 Redis에 리프레시 토큰을 저장한다. 테스트 뒤 cleanup.sql로 회원을 지우면 토큰은 만료 때 사라진다.
// 실행: README.md
import http from "k6/http";
import { check } from "k6";

const BASE_URL = __ENV.BASE_URL || "http://host.docker.internal:8080";

export const options = {
  scenarios: {
    login: {
      executor: "ramping-arrival-rate",
      startRate: 5,
      timeUnit: "1s",
      preAllocatedVUs: 50,
      maxVUs: 200,
      stages: [
        { duration: "30s", target: 5 },
        { duration: "30s", target: 20 },
        { duration: "30s", target: 20 },
        { duration: "30s", target: 40 },
        { duration: "30s", target: 40 },
      ],
    },
  },
  thresholds: {
    http_req_failed: ["rate<0.01"],
    http_req_duration: ["p(95)<1000"],
  },
  summaryTrendStats: ["avg", "med", "p(90)", "p(95)", "p(99)", "max"],
};

export default function () {
  const n = String(1 + Math.floor(Math.random() * 1000)).padStart(4, "0");
  const res = http.post(
    `${BASE_URL}/api/auth/login`,
    JSON.stringify({ email: `loadtest${n}@load.test`, password: "password123", rememberMe: false }),
    { headers: { "Content-Type": "application/json" }, tags: { name: "login" } },
  );
  check(res, { "로그인 200": (r) => r.status === 200 });
}
