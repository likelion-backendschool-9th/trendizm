// 조회 부하 테스트: 밈 검색 화면을 쓰는 사람을 흉내 낸다. 로그인 없이 공개 API만 부른다.
// 동시 사용자(VU)를 10 → 50 → 100명으로 늘리며 단계마다 1분씩 유지한다. 한 명은 요청 사이에 1초 쉰다(사람이 화면을 보는 시간).
//   40% 최근 문서 목록      GET /api/lookup/memes?page=0&size=20
//   25% 키워드 검색(부분 일치) GET /api/lookup/memes?keyword=킹   ← LIKE '%킹%'라 인덱스를 못 탄다. 병목 후보
//       그중 20%는 데이터에 없는 키워드(keyword-miss). 결과가 없으면 정렬 인덱스를 끝까지 훑어 오히려 느릴 수 있다
//   15% 단어 정확히 찾기     GET /api/lookup/memes?q=킹받
//   20% 문서 하나 + 의견 목록 GET /api/lookup/memes/{id}, /api/lookup/memes/{id}/interpretations
// 실행: README.md
import http from "k6/http";
import { check, sleep } from "k6";

const BASE_URL = __ENV.BASE_URL || "http://host.docker.internal:8080";
const OK_OR_NOT_FOUND = http.expectedStatuses(200, 404);
const SYLLABLES = ["갓", "생", "킹", "받", "네", "알", "잘", "딱", "깔", "센", "점", "메", "추", "폼", "미", "쳤", "럭", "키", "비", "짤"];
/** seed.sql에 없는 음절. 결과가 0건인 키워드 검색에 쓴다 */
const MISS_KEYWORDS = ["뷁", "햏", "똠", "쀍"];

export const options = {
  scenarios: {
    browse: {
      executor: "ramping-vus",
      startVUs: 0,
      stages: [
        { duration: "20s", target: 10 },
        { duration: "1m", target: 10 },
        { duration: "20s", target: 50 },
        { duration: "1m", target: 50 },
        { duration: "20s", target: 100 },
        { duration: "1m", target: 100 },
        { duration: "20s", target: 0 },
      ],
      gracefulRampDown: "10s",
    },
  },
  // 기준을 넘으면 k6가 실패(종료 코드 99)로 끝난다. 결과 표의 "통과" 판단에 쓴다
  thresholds: {
    http_req_failed: ["rate<0.01"],
    http_req_duration: ["p(95)<500"],
    "http_req_duration{name:keyword-search}": ["p(95)<800"],
    "http_req_duration{name:keyword-miss}": ["p(95)<800"],
  },
  summaryTrendStats: ["avg", "med", "p(90)", "p(95)", "p(99)", "max"],
};

/**
 * 테스트 시작 전에 한 번: 상세 조회에 쓸 문서 id 범위를 구한다.
 * 목록은 최신순이라 첫 쪽은 최근 문서, 마지막 쪽은 오래된 문서다. 두 쪽의 id로 범위를 잡는다(범위 안의 빈 id는 404로 센다)
 */
export function setup() {
  const first = http.get(`${BASE_URL}/api/lookup/memes?page=0&size=100`);
  check(first, { "setup 첫 쪽 200": (r) => r.status === 200 });
  const totalPages = first.json("totalPages");
  if (!totalPages) {
    throw new Error("문서가 없습니다. seed.sql을 먼저 넣으세요.");
  }
  const last = http.get(`${BASE_URL}/api/lookup/memes?page=${totalPages - 1}&size=100`);
  const ids = [...first.json("content"), ...last.json("content")].map((meme) => meme.id);
  return { minId: Math.min(...ids), maxId: Math.max(...ids) };
}

function pick(list) {
  return list[Math.floor(Math.random() * list.length)];
}

export default function (data) {
  const roll = Math.random();
  if (roll < 0.4) {
    const page = Math.floor(Math.random() * 5);
    const res = http.get(`${BASE_URL}/api/lookup/memes?page=${page}&size=20`, { tags: { name: "recent-list" } });
    check(res, { "목록 200": (r) => r.status === 200 });
  } else if (roll < 0.65) {
    const miss = Math.random() < 0.2;
    const keyword = encodeURIComponent(pick(miss ? MISS_KEYWORDS : SYLLABLES));
    const res = http.get(`${BASE_URL}/api/lookup/memes?keyword=${keyword}&page=0&size=20`, {
      tags: { name: miss ? "keyword-miss" : "keyword-search" },
    });
    check(res, { "키워드 검색 200": (r) => r.status === 200 });
  } else if (roll < 0.8) {
    const word = encodeURIComponent(pick(SYLLABLES) + pick(SYLLABLES));
    const res = http.get(`${BASE_URL}/api/lookup/memes?q=${word}&page=0&size=20`, { tags: { name: "exact-word" } });
    check(res, { "단어 찾기 200": (r) => r.status === 200 });
  } else {
    const id = data.minId + Math.floor(Math.random() * (data.maxId - data.minId + 1));
    // 범위 안의 빈 id는 404가 정상이라 실패로 세지 않는다
    const meme = http.get(`${BASE_URL}/api/lookup/memes/${id}`, {
      tags: { name: "meme-detail" },
      responseCallback: OK_OR_NOT_FOUND,
    });
    check(meme, { "문서 200 또는 404": (r) => r.status === 200 || r.status === 404 });
    const opinions = http.get(`${BASE_URL}/api/lookup/memes/${id}/interpretations?page=0&size=20`, {
      tags: { name: "interpretations" },
      responseCallback: OK_OR_NOT_FOUND,
    });
    check(opinions, { "의견 200 또는 404": (r) => r.status === 200 || r.status === 404 });
  }
  sleep(1);
}
