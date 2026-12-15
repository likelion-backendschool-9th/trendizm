// 포트원(PG) 결제 웹훅. 포트원 서버가 부르므로 브라우저 요청을 위한 일반 BFF(app/api/[...path])와 따로 둔다(이 파일이 먼저 맞는다).
// - 백엔드가 원문 바이트로 서명을 확인하므로 본문은 받은 그대로(arrayBuffer) 넘긴다. JSON으로 읽었다가 다시 만들면 서명이 틀린다.
// - 헤더는 content-type과 서명 헤더(webhook-id·webhook-timestamp·webhook-signature)만 넘긴다. 쿠키·Authorization은 넘기지 않는다.
// - 다른 사이트 쓰기 요청 검사(isCrossSiteWrite)는 하지 않는다. 브라우저가 아니라 서버가 보내는 요청이고, 인증은 백엔드의 서명 확인이다.
// - 백엔드 응답 상태를 그대로 돌려준다. 2xx가 아니면 포트원이 나중에 다시 보낸다.
import type { NextRequest } from "next/server";
import { BACKEND_URL, backendUnavailable } from "@/lib/api/bff";

const FORWARD_REQUEST_HEADERS = ["content-type", "webhook-id", "webhook-timestamp", "webhook-signature"];

export async function POST(request: NextRequest) {
  const headers = new Headers();
  for (const name of FORWARD_REQUEST_HEADERS) {
    const value = request.headers.get(name);
    if (value) {
      headers.set(name, value);
    }
  }

  let backendResponse: Response;
  try {
    backendResponse = await fetch(`${BACKEND_URL}/api/points/webhook`, {
      method: "POST",
      headers,
      body: await request.arrayBuffer(),
      redirect: "manual",
      cache: "no-store",
    });
  } catch {
    return backendUnavailable();
  }
  return new Response(backendResponse.body, {
    status: backendResponse.status,
    headers: { "content-type": backendResponse.headers.get("content-type") ?? "application/json" },
  });
}
