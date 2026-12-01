import Link from "next/link";
import styles from "@/app/not-found.module.css";
import Logo from "@/components/Logo";

// 없는 주소로 들어왔거나 notFound()를 부른 화면(없는 카테고리 등)에 보인다.
// 와이어프레임에는 없고, Next 기본 404 화면 대신 같은 디자인으로 보이게 추가했다.

export default function NotFound() {
  return (
    <main className={`container ${styles.page}`}>
      <Logo variant="mark" size={48} />
      <h1 className={styles.title}>페이지를 찾을 수 없어요</h1>
      <p className={styles.desc}>주소가 바뀌었거나 삭제된 페이지일 수 있어요.</p>
      <div className={styles.actions}>
        <Link href="/" className="btn btn-primary">
          홈으로
        </Link>
        <Link href="/lookup" className="btn btn-secondary">
          밈 검색하기
        </Link>
      </div>
    </main>
  );
}
