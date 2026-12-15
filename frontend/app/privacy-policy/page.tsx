import type { Metadata } from "next";
import PolicyPage from "@/app/_components/PolicyPage";
import { PRIVACY_POLICY } from "@/lib/policies";

// 개인정보 처리방침 (#213). 내용은 lib/policies.ts, 화면 틀은 app/_components/PolicyPage.tsx다.

export const metadata: Metadata = { title: PRIVACY_POLICY.title };

export default function Page() {
  return <PolicyPage document={PRIVACY_POLICY} />;
}
