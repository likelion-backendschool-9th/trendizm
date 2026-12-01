import styles from "@/app/item/_components/ItemLoading.module.css";

// 아이템 목록·상세를 불러오는 동안 보여 주는 자리 표시. 각 페이지의 Suspense fallback이 쓴다.
// 실제 화면과 비슷한 자리에 회색 상자(.b-skel)를 놓아 내용이 들어올 때 화면이 덜 밀리게 한다.
// 회색 상자는 꾸밈이라 스크린 리더에서 빼고, "불러오는 중..."만 읽게 한다.
export default function ItemLoading({ variant }: { variant: "list" | "detail" }) {
  return (
    <main className="b-page b-page-wide" aria-busy="true">
      <div className={`b-wrap ${variant === "list" ? "b-wrap-list" : ""} ${styles.wrap}`}>
        <p role="status" className="sr-only">
          불러오는 중...
        </p>
        <div aria-hidden="true" className={styles.stack}>
          {variant === "list" ? (
            <>
              <span className={`b-skel ${styles.title}`} />
              <span className={`b-skel ${styles.tabs}`} />
              {Array.from({ length: 4 }, (_, index) => (
                <span key={index} className={`b-skel ${styles.row}`} />
              ))}
            </>
          ) : (
            <>
              <span className={`b-skel ${styles.line} ${styles.short}`} />
              <span className={`b-skel ${styles.title}`} />
              <span className={`b-skel ${styles.article}`} />
              <span className={`b-skel ${styles.row}`} />
              <span className={`b-skel ${styles.row}`} />
            </>
          )}
        </div>
      </div>
    </main>
  );
}
