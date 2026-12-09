import type { Metadata } from "next";
import Link from "next/link";
import styles from "@/app/_components/auth.module.css";
import pageStyles from "@/app/withdrawn/page.module.css";
import Icon from "@/components/Icon";

export const metadata: Metadata = {
  title: "탈퇴 완료",
};

// 회원 탈퇴 완료 (withdrawn). 회원 탈퇴 화면(mypage/withdrawal)에서 탈퇴에 성공하면 온다.
// 이때는 이미 로그아웃된 상태라서, 로그인이 필요한 /mypage 아래가 아니라 여기에 둔다. 사이드바도 보이지 않는다(siteMenu.ts의 isAuthPath).
// 안내 문구는 탈퇴 화면의 안내(WithdrawForm.tsx의 NOTICES)와 같은 내용이어야 한다.
export default function WithdrawnPage() {
  return (
    <main className={styles.page}>
      <nav aria-label="경로" className="breadcrumb">
        <Link href="/">홈</Link>
        <span aria-current="page">회원 탈퇴</span>
      </nav>
      <div className={pageStyles.head}>
        <div aria-hidden className={styles.symbol}>
          <Icon name="check" size={28} strokeWidth={2} />
        </div>
        <h1 className={styles.title}>탈퇴가 완료되었습니다</h1>
        <p className={styles.desc}>그동안 trendizm을 이용해 주셔서 감사합니다.</p>
      </div>

      <section className={`panel ${styles.guide}`}>
        <h2>30일 안에는 계정을 복구할 수 있어요</h2>
        <p>
          30일 안에 다시 로그인하면 계정을 복구할 수 있습니다.
          <br />
          30일이 지나면 계정 정보가 삭제되고 복구할 수 없습니다.
          <br />
          작성한 글과 댓글은 삭제되지 않고 작성자가 &lsquo;탈퇴한 회원&rsquo;으로 표시됩니다.
        </p>
      </section>

      <div className={styles.actions}>
        <Link href="/" className="btn btn-primary btn-lg btn-block">
          홈으로
        </Link>
        <Link href="/login" className="btn btn-ghost btn-block">
          로그인해서 계정 복구하기
        </Link>
      </div>
    </main>
  );
}
