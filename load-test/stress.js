// 한계 찾기(스트레스) 테스트: 쉬는 시간 없이 초당 요청 수를 100 → 300 → 600 → 1000건으로 올린다.
// 조회 섞기: 최근 목록 40%, 키워드 검색 25%(그중 20%는 없는 키워드), 단어 찾기 15%, 문서 상세 10%, 의견 목록 10%.
// 의견 목록은 요청 하나에 쿼리 4개(문서·의견·개수·작성자 닉네임)를 쓰는 가장 무거운 조회다. 로그인 없이 공개 API만 부른다.
// 요청을 다 못 보내면(dropped_iterations) 실패로 친다. 서버가 아니라 k6 쪽 한계(maxVUs)일 수도 있으니 결과에서 같이 본다.
// 어느 단계에서 응답이 느려지거나(p95) 실패가 생기는지, 그때 CPU·DB 중 어디가 먼저 차는지 본다.
// 실패율이 5%를 넘으면 PC를 보호하려고 바로 멈춘다(abortOnFail). 약 6분 걸린다.
// 특정 부하만 보고 싶으면 RATE(초당 요청 수)와 DURATION을 넘긴다. 20초 동안 그 부하까지 올린 뒤 DURATION만큼 유지한다.
//   예: -e RATE=700 -e DURATION=1m  → 약 1분 20초
// 실행: README.md
import http from "k6/http";
import { check } from "k6";

const RATE = Number(__ENV.RATE || 0);
const DURATION = __ENV.DURATION || "1m";
const STAGES = RATE > 0
    ? [{ duration: "20s", target: RATE }, { duration: DURATION, target: RATE }]
    : [
        { duration: "30s", target: 100 },
        { duration: "1m", target: 100 },
        { duration: "30s", target: 300 },
        { duration: "1m", target: 300 },
        { duration: "30s", target: 600 },
        { duration: "1m", target: 600 },
        { duration: "30s", target: 1000 },
        { duration: "1m", target: 1000 },
      ];

const BASE_URL = __ENV.BASE_URL || "http://host.docker.internal:8080";
const OK_OR_NOT_FOUND = http.expectedStatuses(200, 404);
const SYLLABLES = ["갓", "생", "킹", "받", "네", "알", "잘", "딱", "깔", "센", "점", "메", "추", "폼", "미", "쳤", "럭", "키", "비", "짤"];
/** seed.sql에 없는 음절. 결과가 0건인 키워드 검색에 쓴다 */
const MISS_KEYWORDS = ["뷁", "햏", "똠", "쀍"];

export const options = {
  scenarios: {
    stress: {
      executor: "ramping-arrival-rate",
      startRate: 50,
      timeUnit: "1s",
      preAllocatedVUs: 100,
      maxVUs: 1000,
      stages: STAGES,
    },
  },
  thresholds: {
    // 실패가 5%를 넘으면 10초 뒤(일시적인 튐은 넘긴다) 테스트를 멈춘다
    http_req_failed: [{ threshold: "rate<0.05", abortOnFail: true, delayAbortEval: "10s" }],
    // 목표만큼 요청을 보내지 못하면(VU 부족 등) 실패 0%여도 통과로 보지 않는다
    dropped_iterations: ["count<1"],
    http_req_duration: ["p(95)<500"],
    "http_req_duration{name:recent-list}": ["p(95)<500"],
    "http_req_duration{name:keyword-search}": ["p(95)<800"],
    "http_req_duration{name:keyword-miss}": ["p(95)<800"],
    "http_req_duration{name:exact-word}": ["p(95)<500"],
    "http_req_duration{name:meme-detail}": ["p(95)<500"],
    "http_req_duration{name:interpretations}": ["p(95)<500"],
  },
  summaryTrendStats: ["avg", "med", "p(90)", "p(95)", "p(99)", "max"],
};

/** read.js와 같다: 상세 조회에 쓸 문서 id 범위 */
export function setup() {
  const first = http.get(`${BASE_URL}/api/lookup/memes?page=0&size=100`);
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

/** 범위 안의 빈 id는 404가 정상이라 실패로 세지 않는다 */
function randomId(data) {
  return data.minId + Math.floor(Math.random() * (data.maxId - data.minId + 1));
}

// 요청 하나씩 보낸다(arrival-rate는 "초당 반복 수"라 한 번에 한 요청이어야 초당 요청 수와 같아진다)
export default function (data) {
  const roll = Math.random();
  let res;
  if (roll < 0.4) {
    res = http.get(`${BASE_URL}/api/lookup/memes?page=${Math.floor(Math.random() * 5)}&size=20`, {
      tags: { name: "recent-list" },
    });
  } else if (roll < 0.65) {
    const miss = Math.random() < 0.2;
    res = http.get(`${BASE_URL}/api/lookup/memes?keyword=${encodeURIComponent(pick(miss ? MISS_KEYWORDS : SYLLABLES))}&page=0&size=20`, {
      tags: { name: miss ? "keyword-miss" : "keyword-search" },
    });
  } else if (roll < 0.8) {
    res = http.get(`${BASE_URL}/api/lookup/memes?q=${encodeURIComponent(pick(SYLLABLES) + pick(SYLLABLES))}&page=0&size=20`, {
      tags: { name: "exact-word" },
    });
  } else if (roll < 0.9) {
    res = http.get(`${BASE_URL}/api/lookup/memes/${randomId(data)}`, {
      tags: { name: "meme-detail" },
      responseCallback: OK_OR_NOT_FOUND,
    });
  } else {
    res = http.get(`${BASE_URL}/api/lookup/memes/${randomId(data)}/interpretations?page=0&size=20`, {
      tags: { name: "interpretations" },
      responseCallback: OK_OR_NOT_FOUND,
    });
  }
  check(res, { "응답 200(상세는 404도)": (r) => r.status === 200 || r.status === 404 });
}
