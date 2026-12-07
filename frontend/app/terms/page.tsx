import type { Metadata } from "next";
import PolicyPage from "@/app/_components/PolicyPage";
import { TERMS } from "@/lib/policies";

// 이용약관 (#213). 내용은 lib/policies.ts, 화면 틀은 app/_components/PolicyPage.tsx다.

export const metadata: Metadata = { title: TERMS.title };

export default function Page() {
  return <PolicyPage document={TERMS} />;
}
