import Link from "next/link";
import { Suspense } from "react";
import HomeIntroBanner from "@/app/_home/HomeIntroBanner";
import HomeItems, { HomeItemsSkeleton } from "@/app/_home/HomeItems";
import HomeLatestMemes from "@/app/_home/HomeLatestMemes";
import HomePopular from "@/app/_home/HomePopular";
import HomeRanking, { HomeRankingSkeleton } from "@/app/_home/HomeRanking";
import HomeRatings, { HomeRatingsSkeleton } from "@/app/_home/HomeRatings";
import HomeSearch from "@/app/_home/HomeSearch";
import { LONG_VIDEOS, SHORT_VIDEOS, type HomeVideo } from "@/app/_home/sample";
import styles from "@/app/page.module.css";
import Icon from "@/components/Icon";

// 메인페이지. 검색이 맨 위에 있고, 그 아래는 서비스별로 독립된 블록이다.
//   1. 밈 검색(검색 상자 + 많이 찾는 밈) / 최근 밈
//   2. 플랫폼별 트렌드 순위(세 플랫폼의 TOP 3)
//   3. 트렌드 아이템(질문 줄) / 호·불호 평점(비율 막대 줄)
//   4. 피드(롱폼 2 + 숏폼 2)
// 많이 찾는 밈·순위·아이템·평점·최근 밈은 백엔드에서 불러온다(<Suspense> 안. 한 블록이 실패해도 그 블록만 안내로 바뀐다).
// 피드는 API가 생길 때까지 예시 데이터를 쓴다(app/_home/sample.ts).
// 모양은 공용 클래스(styles/components-b.css의 b-*)가 정하고, 배치는 page.module.css에 있다.

export default function HomePage() {
  return (
    <main className="b-page b-page-wide">
      <div className={`b-wrap ${styles.home}`}>
        {/* 처음 온 사람에게만 서비스 소개 안내 한 줄(#247). 닫으면 다시 안 보인다 */}
        <HomeIntroBanner />

        {/* 1. 밈 검색 + 최근 밈 */}
        <section className={styles.hero}>
          <div>
            <p className="b-eyebrow">밈 검색 · 단어부터 링크까지, 맥락을 한눈에</p>
            <h1 className={styles.heroTitle}>
              지금 뜨는 밈, <em>무슨 뜻일까?</em>
            </h1>
            <HomeSearch />
            <div className={styles.popular}>
              <span className="b-mut">많이 찾는 밈</span>
              <Suspense fallback={null}>
                <HomePopular />
              </Suspense>
            </div>
          </div>
          {/* <Suspense>는 HomeLatestMemes 안에 있다 */}
          <HomeLatestMemes />
        </section>

        {/* 2. 플랫폼별 트렌드 순위 */}
        <section className={styles.block} aria-labelledby="home-ranking">
          <div className="b-secbar">
            <div>
              <h2 id="home-ranking" className="b-h-sec">
                플랫폼별 트렌드 순위
              </h2>
              <p className={`b-mut b-fs-meta ${styles.secDesc}`}>지금 많이 이야기하는 키워드 TOP 3</p>
            </div>
            <Link href="/ranking" className="b-more">
              전체 순위 <Icon name="chevron-right" size={16} />
            </Link>
          </div>
          <Suspense fallback={<HomeRankingSkeleton />}>
            <HomeRanking />
          </Suspense>
        </section>

        {/* 3. 트렌드 아이템 + 호·불호 평점 */}
        <div className={styles.duo}>
          <section className={styles.blockTight} aria-labelledby="home-item">
            <div className="b-secbar">
              <div>
                <h2 id="home-item" className="b-h-sec">
                  트렌드 아이템
                </h2>
                <p className={`b-mut b-fs-meta ${styles.secDesc}`}>지금 뜨는 아이템, 질문과 추천으로 발견</p>
              </div>
              <Link href="/item" className="b-more">
                더보기 <Icon name="chevron-right" size={16} />
              </Link>
            </div>
            <Suspense fallback={<HomeItemsSkeleton />}>
              <HomeItems />
            </Suspense>
          </section>

          <section className={styles.blockTight} aria-labelledby="home-rating">
            <div className="b-secbar">
              <div>
                <h2 id="home-rating" className="b-h-sec">
                  콘텐츠별 호·불호 평점
                </h2>
                <p className={`b-mut b-fs-meta ${styles.secDesc}`}>사람들의 반응을 비율로 한눈에</p>
              </div>
              <Link href="/rating" className="b-more">
                더보기 <Icon name="chevron-right" size={16} />
              </Link>
            </div>
            <Suspense fallback={<HomeRatingsSkeleton />}>
              <HomeRatings />
            </Suspense>
          </section>
        </div>

        {/* 4. 피드 */}
        <section className={styles.block} aria-labelledby="home-feed">
          <div className="b-secbar">
            <div>
              <h2 id="home-feed" className="b-h-sec">
                피드 · 롱폼 / 숏폼
              </h2>
              <p className={`b-mut b-fs-meta ${styles.secDesc}`}>내 관심사에 맞는 영상을 골라보세요.</p>
            </div>
            <Link href="/feed" className="b-more">
              더보기 <Icon name="chevron-right" size={16} />
            </Link>
          </div>
          <ul className={styles.feed}>
            {LONG_VIDEOS.map((video) => (
              <li key={video.id}>
                <VideoCard video={video} href="/feed/long" />
              </li>
            ))}
            {SHORT_VIDEOS.map((video) => (
              <li key={video.id}>
                <VideoCard video={video} href="/feed/short" vertical />
              </li>
            ))}
          </ul>
        </section>
      </div>
    </main>
  );
}

/** 피드의 영상 한 칸. 아직 영상 주소가 없어 피드 화면으로 보낸다 */
function VideoCard({ video, href, vertical = false }: { video: HomeVideo; href: string; vertical?: boolean }) {
  return (
    <Link href={href} className={styles.vc}>
      <span className={`b-thumb ${vertical ? "b-thumb-v" : ""} ${styles.vcThumb}`}>
        <span className={styles.play}>
          <Icon name="play" size={18} />
        </span>
        <span className="b-dur num">{video.duration}</span>
      </span>
      <h3 className={styles.vcTitle}>{video.title}</h3>
      <div className={`b-meta ${styles.vcMeta}`}>
        <span className="b-plat" data-platform={video.platform.slug}>
          {video.platform.label}
        </span>
        {video.channel && (
          <>
            <span className="b-dot" />
            <span className={styles.vcChannel}>{video.channel}</span>
          </>
        )}
        <span className="b-dot" />
        <span className="num">{video.views}</span>
      </div>
    </Link>
  );
}
