"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import styles from "@/components/LoginPrompt.module.css";

type LoginPromptProps = {
  /** 무엇을 할 수 있는지. 예: "로그인하면 후기를 남길 수 있어요." */
  message: string;
};

// 로그인하지 않은 사람에게 글쓰기 입력칸 대신 보이는 안내와 [로그인] 버튼.
// 입력칸을 그대로 두면 다 쓰고 저장할 때 로그인 화면으로 넘어가면서 쓴 내용이 사라져서, 처음부터 로그인을 먼저 권한다.
// 로그인한 뒤에는 지금 화면으로 돌아온다(next는 로그인 화면이 sameOriginUrl로 확인한다).
// 모양은 styles/components-b.css를 쓰는 화면(/rating, /item)에 맞췄다.
export default function LoginPrompt({ message }: LoginPromptProps) {
  const pathname = usePathname();
  return (
    <div className={styles.prompt}>
      <p>{message}</p>
      <Link href={`/login?next=${encodeURIComponent(pathname)}`} className="b-btn b-btn-sec b-btn-sm">
        로그인
      </Link>
    </div>
  );
}
