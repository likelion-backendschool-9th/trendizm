import type { Metadata } from "next";
import PolicyPage from "@/app/_components/PolicyPage";
import { OPERATION_POLICY } from "@/lib/policies";

// 운영정책 (#213). 내용은 lib/policies.ts, 화면 틀은 app/_components/PolicyPage.tsx다.

export const metadata: Metadata = { title: OPERATION_POLICY.title };

export default function Page() {
  return <PolicyPage document={OPERATION_POLICY} />;
}
