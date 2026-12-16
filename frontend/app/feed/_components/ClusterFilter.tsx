"use client";

import Link from "next/link";
import { usePathname, useRouter, useSearchParams } from "next/navigation";
import {
  createContext,
  startTransition,
  use,
  useEffect,
  useId,
  useMemo,
  useOptimistic,
  useRef,
  useState,
  type ReactNode,
} from "react";
import styles from "@/app/feed/_components/VideoFeed.module.css";
import {
  CLUSTER_PARAM,
  parseClusterIds,
  withClusters,
} from "@/app/feed/_lib/clusterFilter";
import type { Cluster, PreviewCluster } from "@/app/feed/_lib/types";
import Icon from "@/components/Icon";

// 피드 화면의 클러스터 칩 거르기(#314). 고른 클러스터는 주소(?c=)에 두고, 바꾸면 주소만 바꾼다.
// 그러면 서버가 그 클러스터로 거른 영상을 다시 그린다(VideoFeed의 Feeds). 칩·초기화·탭·떠 있는 버튼이 같은 값을 본다.
// 주소가 바뀌어 서버가 다시 그릴 때까지 잠깐 걸리므로, 누른 즉시 칩이 바뀌어 보이게 고른 값을 낙관적으로 먼저 보인다(useOptimistic).
// 낙관 값은 이 화면 전체가 같이 보도록 ClusterSelectionProvider에 두고, 주소 이동(전환)이 끝나거나 취소되면 React가 버린다.
// 그래서 칩을 누르자마자 다른 메뉴로 가도 낙관 값이 남지 않는다. 이 파일의 컴포넌트(Provider 빼고)는 주소(useSearchParams)를 읽어서
// <Suspense> 안에 둔다.

type OptimisticSelection = {
  /** 이동 중일 때 먼저 보일 선택. 이동 중이 아니면 null이고 주소의 값을 쓴다 */
  value: number[] | null;
  set: (ids: number[]) => void;
};

const OptimisticContext = createContext<OptimisticSelection>({ value: null, set: () => {} });

/** 피드 화면(VideoFeed)을 감싼다. 칩·초기화·탭·떠 있는 버튼이 같은 낙관 값을 본다 */
export function ClusterSelectionProvider({ children }: { children: ReactNode }) {
  const [value, set] = useOptimistic<number[] | null, number[]>(null, (_, ids) => ids);
  return <OptimisticContext value={{ value, set }}>{children}</OptimisticContext>;
}

/**
 * 고른 클러스터와 바꾸는 방법. clusters를 넘기면 그 안에 있는(지금 칩으로 보이는) 것만 고른 것으로 본다.
 * 주소의 id가 지금 칩에 없으면(로그인 전후로 칩이 바뀜, 다른 사람이 보낸 주소) 서버도 그 id로 거르지 않으므로(VideoFeed의 Feeds)
 * 화면에 보이는 칩과 실제로 거르는 조건이 늘 같다
 */
function useClusterSelection(clusters?: readonly Cluster[]) {
  const params = useSearchParams();
  const pathname = usePathname();
  const router = useRouter();
  const optimistic = use(OptimisticContext);
  const raw = params.get(CLUSTER_PARAM);
  const fromUrl = useMemo(
    () => parseClusterIds(raw).filter((id) => !clusters || clusters.some((cluster) => cluster.id === id)),
    [raw, clusters],
  );

  const selected = optimistic.value ?? fromUrl;

  function select(ids: number[]) {
    // 낙관 값은 이 전환(주소 이동과 서버가 다시 그리기)이 끝날 때까지만 보인다
    startTransition(() => {
      optimistic.set(ids);
      router.replace(withClusters(pathname, ids), { scroll: false });
    });
  }

  return {
    selected,
    toggle: (id: number) =>
      select(
        selected.includes(id)
          ? selected.filter((each) => each !== id)
          : [...selected, id],
      ),
    clear: () => select([]),
  };
}

/** 칩 목록. 누르면 고르고 다시 누르면 푼다. 여러 개 고를 수 있고 아무것도 고르지 않으면 전체다 */
export function ClusterChips({
  clusters,
  className,
}: {
  clusters: PreviewCluster[];
  className?: string;
}) {
  const { selected, toggle } = useClusterSelection(clusters);
  return (
    <ul className={className ?? styles.keywordList}>
      {clusters.map((cluster) => (
        <li key={cluster.id}>
          <button
            type="button"
            className={clusterChipClass(cluster)}
            aria-pressed={selected.includes(cluster.id)}
            onClick={() => toggle(cluster.id)}
          >
            {cluster.name}
          </button>
        </li>
      ))}
    </ul>
  );
}

/** 주소를 읽기 전(서버에서 그릴 때)의 칩. 고른 상태 없이 그린다 */
export function ClusterChipsFallback({ clusters }: { clusters: PreviewCluster[] }) {
  return (
    <ul className={styles.keywordList}>
      {clusters.map((cluster) => (
        <li key={cluster.id}>
          <button type="button" className={clusterChipClass(cluster)} aria-pressed={false}>
            {cluster.name}
          </button>
        </li>
      ))}
    </ul>
  );
}

/**
 * 칩의 클래스. 로그인 회원에게 인기 클러스터로 채운 칩(mine false)은 투명한 면에 그라데이션 테두리다.
 * 내 클러스터(true)와 비로그인(null)은 기본 칩이다.
 * 이 파일("use client") 밖에서 부르지 않는다. 서버 컴포넌트는 클라이언트 모듈의 함수를 부를 수 없다(위의 ClusterChipsFallback을 그린다)
 */
function clusterChipClass(cluster: PreviewCluster): string {
  return cluster.mine === false ? `chip ${styles.popularChip}` : "chip";
}

/** 선택 초기화. 고른 칩이 없으면 보이지 않는다 */
export function ClusterReset({ clusters }: { clusters: Cluster[] }) {
  const { selected, clear } = useClusterSelection(clusters);
  if (selected.length === 0) {
    return null;
  }
  return <ResetButton onClick={clear} className={styles.titleReset} />;
}

function ResetButton({ onClick, className }: { onClick: () => void; className?: string }) {
  return (
    <button
      type="button"
      aria-label="선택 초기화"
      title="선택 초기화"
      className={`btn btn-ghost btn-icon btn-pill${className ? ` ${className}` : ""}`}
      onClick={onClick}
    >
      <Icon name="mop" size={19} />
    </button>
  );
}

/** 전체·숏폼·롱폼 탭. 고른 클러스터를 탭을 옮겨도 유지한다 */
export function FeedTabs({
  tabs,
  current,
}: {
  tabs: readonly { variant: string; label: string; href: string }[];
  current: string;
}) {
  const { selected } = useClusterSelection();
  return (
    <nav aria-label="영상 길이" className="segmented">
      {tabs.map((tab) => (
        <Link
          key={tab.variant}
          href={withClusters(tab.href, selected)}
          aria-current={tab.variant === current ? "page" : undefined}
          className="segment"
        >
          {tab.label}
        </Link>
      ))}
    </nav>
  );
}

/** 탭의 주소. 서버에서 그릴 때(주소를 읽기 전)는 클러스터 없이 그린다 */
export function FeedTabsFallback({
  tabs,
  current,
}: {
  tabs: readonly { variant: string; label: string; href: string }[];
  current: string;
}) {
  return (
    <nav aria-label="영상 길이" className="segmented">
      {tabs.map((tab) => (
        <Link
          key={tab.variant}
          href={tab.href}
          aria-current={tab.variant === current ? "page" : undefined}
          className="segment"
        >
          {tab.label}
        </Link>
      ))}
    </nav>
  );
}

/**
 * 오른쪽 아래에 떠 있는 클러스터 버튼. 칩 영역(이 컴포넌트를 감싼 요소)이 화면 위로 사라질 만큼 내리면 나타나고,
 * 누르면 버튼 자리에 같은 칩 목록을 연다(데스크톱: 작은 창, 좁은 화면: 아래에서 올라오는 시트).
 * 창 머리에 제목·개수(countLabel), 선택 초기화, 닫기(X)가 있다. 닫기·바깥 누르기·Esc로 닫으면 다시 버튼이 된다
 */
export function ClusterFloatingButton({ clusters, countLabel }: { clusters: PreviewCluster[]; countLabel: string }) {
  const { selected, clear } = useClusterSelection(clusters);
  const [shown, setShown] = useState(false);
  const [open, setOpen] = useState(false);
  const wrapRef = useRef<HTMLDivElement>(null);
  const markerRef = useRef<HTMLSpanElement>(null);
  const fabRef = useRef<HTMLButtonElement>(null);
  const closeRef = useRef<HTMLButtonElement>(null);
  // 닫은 뒤 키보드 초점을 버튼으로 돌려줄지(닫기 버튼·Esc로 닫았을 때)
  const returnFocus = useRef(false);
  const panelId = useId();

  // 칩이 화면 위쪽으로 완전히 지나갔을 때만 보인다(아래에 있어서 안 보이는 처음 화면에서는 숨긴다).
  // 칩 영역은 id로 찾지 않고 감싼 요소를 쓴다. 탭을 오가면 Next가 이전 화면을 숨긴 채 남겨 두어 같은 id가 둘이 될 수 있다
  useEffect(() => {
    const anchor = markerRef.current?.parentElement;
    if (!anchor) {
      return;
    }
    const observer = new IntersectionObserver(([entry]) => {
      const passed =
        !entry.isIntersecting && entry.boundingClientRect.bottom < 0;
      setShown(passed);
      if (!passed) {
        setOpen(false);
      }
    });
    observer.observe(anchor);
    return () => observer.disconnect();
  }, []);

  useEffect(() => {
    if (!open) {
      return;
    }
    function onPointerDown(event: PointerEvent) {
      if (!wrapRef.current?.contains(event.target as Node)) {
        setOpen(false);
      }
    }
    function onKeyDown(event: KeyboardEvent) {
      if (event.key === "Escape") {
        close();
      }
    }
    document.addEventListener("pointerdown", onPointerDown);
    document.addEventListener("keydown", onKeyDown);
    return () => {
      document.removeEventListener("pointerdown", onPointerDown);
      document.removeEventListener("keydown", onKeyDown);
    };
  }, [open]);

  // 열면 닫기 버튼에, 닫으면 떠 있는 버튼에 초점을 둔다
  useEffect(() => {
    if (open) {
      closeRef.current?.focus();
    } else if (returnFocus.current) {
      returnFocus.current = false;
      fabRef.current?.focus();
    }
  }, [open]);

  function close() {
    returnFocus.current = true;
    setOpen(false);
  }

  const marker = <span ref={markerRef} hidden />;
  if (!shown) {
    return marker;
  }

  return (
    <>
      {marker}
      <div ref={wrapRef} className={styles.fabWrap}>
        {open ? (
          <div id={panelId} role="dialog" aria-label="클러스터 선택" className={styles.fabPanel}>
            <div className={styles.fabPanelHead}>
              <p className={styles.fabPanelTitle}>
                알고리즘 클러스터 <span className={styles.keywordCount}>{countLabel}</span>
              </p>
              <div className={styles.fabPanelActions}>
                {selected.length > 0 && <ResetButton onClick={clear} />}
                <button
                  ref={closeRef}
                  type="button"
                  aria-label="닫기"
                  title="닫기"
                  className="btn btn-ghost btn-icon btn-pill"
                  onClick={close}
                >
                  <Icon name="close" size={20} />
                </button>
              </div>
            </div>
            <ClusterChips clusters={clusters} className={styles.fabChips} />
          </div>
        ) : (
          <button
            ref={fabRef}
            type="button"
            // 버튼에 aria-label이 있으면 안의 글자(개수 뱃지)는 읽지 않아서 개수를 라벨에 넣는다
            aria-label={selected.length > 0 ? `클러스터 선택, ${selected.length}개 고름` : "클러스터 선택"}
            aria-expanded={false}
            className={styles.fab}
            onClick={() => setOpen(true)}
          >
            <Icon name="layers" size={22} />
            {selected.length > 0 && (
              <span className={styles.fabCount} aria-hidden>
                {selected.length}
              </span>
            )}
          </button>
        )}
      </div>
    </>
  );
}
