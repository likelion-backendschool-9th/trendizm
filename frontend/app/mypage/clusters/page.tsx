import type { Metadata } from "next";
import styles from "@/app/mypage/clusters/page.module.css";
import Icon, { type IconName } from "@/components/Icon";

// 와이어프레임: 클러스터 설정
// 클러스터는 손잡이(grip)가 붙은 알약으로 그린다. 끌어서 옮기는 동작은 아직 연결하지 않았다(아래 TODO).
// 와이어프레임에 없던 것: "상자 밖으로 끌어 놓으면 삭제" 안내 문구(끌어서 지우는 방법을 화면에서 알 수 없어서 추가).

const QUERY = "AI";

const SEARCH_RESULTS = [
  "AI 음성 도용 제보",
  "AI 영상 삭제 논란",
  "AI 면접 점수 공개",
  "AI 자막 오역 캡처",
  "AI 필터 원본 유출",
  "AI 광고 표절 논란",
  "AI 사진 공모전 수상",
  "AI 캐릭터 무단 학습",
  "AI 보컬 커버 삭제",
  "AI 강의 과제 논쟁",
  "AI 합성 인터뷰 확산",
  "AI 여행 일정 오류",
  "AI 레시피 따라하기",
  "AI 게임 NPC 대화",
  "AI 웹툰 작화 논란",
  "AI 라이브 더빙 사고",
  "AI 쇼츠 요약 오류",
  "AI 회의록 유출",
  "AI 보정 전후 사진",
  "AI 작곡 음원 차트",
  "AI 이력서 합격 후기",
  "AI 코드 리뷰 논쟁",
  "AI 수학 풀이 오답",
  "AI 책 표지 표절",
  "AI 아바타 챌린지",
];

const CLUSTERS = [
  "지브리풍 사진",
  "AI 성우 사칭",
  "무료 영상 생성",
  "챗봇 오답 캡처",
  "프롬프트 유출",
  "AI 면접 후기",
  "자동 자막 오역",
  "신형 모델 공개",
  "AI 그림 저작권",
  "AI 광고 패러디",
  "로봇 바리스타",
  "컴백 티저 날짜",
  "앵콜 라이브 논란",
  "팬미팅 추가 좌석",
  "직캠 100만 조회",
  "최종화 반전 장면",
  "쿠키 영상 해석",
  "웹툰 캐스팅 발표",
  "신작 서버 점검",
  "결승 역전 골",
  "9회말 끝내기",
  "러닝화 재입고",
  "성수 팝업 대기",
  "편의점 신상빵",
  "카페 한정 메뉴",
  "1분 계란찜",
  "제주 항공권 특가",
  "캠핑장 예약 전쟁",
  "반려견 동반 카페",
  "올영 품절템",
  "주가 급등 이유",
  "한강 러닝 인증",
  "전시 굿즈 완판",
];

// 클러스터 설정의 버튼. 적용이 이 구역의 주 행동이다.
const CLUSTER_ACTIONS: { label: string; icon: IconName; className: string }[] = [
  { label: "추가", icon: "plus", className: "btn btn-secondary" },
  { label: "삭제", icon: "trash", className: "btn btn-danger" },
  { label: "적용", icon: "check", className: `btn btn-primary ${styles.apply}` },
];

export const metadata: Metadata = {
  title: "클러스터 설정",
};

export default function ClustersPage() {
  return (
    <main>
      <section>
        <h1 className={styles.title}>클러스터 검색</h1>
        {/* TODO: 클러스터 검색 요청 연결 */}
        <form className={`search-field ${styles.search}`}>
          <Icon name="search" size={18} />
          <input
            type="search"
            name="query"
            placeholder="검색어"
            defaultValue={QUERY}
          />
          <button type="submit" className="btn btn-primary btn-sm btn-pill">
            검색
          </button>
        </form>

        {/* 검색 결과는 잠깐 보이는 목록이라 옅은 면에 두고, 내 설정(아래 카드)과 구분한다. */}
        <div className={`panel card-pad ${styles.box}`}>
          <p className={styles.boxTitle}>
            검색 결과 <span className="num">{SEARCH_RESULTS.length}</span>개
          </p>
          <ul className="chip-group">
            {SEARCH_RESULTS.map((cluster) => (
              <li key={cluster} className={`chip chip-outline ${styles.cluster}`}>
                <Icon name="grip" size={14} />
                {cluster}
              </li>
            ))}
          </ul>
          <p className={styles.hint}>
            <Icon name="info" size={14} strokeWidth={2} />
            클러스터 아이템을 아래 설정으로 끌어 추가
          </p>
        </div>
      </section>

      <section className={styles.section}>
        <h2 className={styles.title}>클러스터 설정</h2>
        {/* TODO: 추가/삭제/적용 연결 */}
        <div className={styles.toolbar}>
          <input
            type="text"
            name="cluster"
            aria-label="추가할 클러스터"
            placeholder="추가할 클러스터"
            className={`input input-sm ${styles.clusterInput}`}
          />
          {CLUSTER_ACTIONS.map((action) => (
            <button key={action.label} type="button" className={action.className}>
              <Icon name={action.icon} size={16} />
              {action.label}
            </button>
          ))}
        </div>

        <div className={`card card-pad ${styles.box}`}>
          <p className={styles.boxTitle}>
            설정된 클러스터 <span className="num">{CLUSTERS.length}</span>개
          </p>
          {/* TODO: 클러스터 하나를 박스 밖으로 끌어 놓으면 삭제 */}
          <ul className="chip-group">
            {CLUSTERS.map((cluster) => (
              <li key={cluster} className={`chip ${styles.cluster}`}>
                <Icon name="grip" size={14} />
                {cluster}
              </li>
            ))}
          </ul>
          <p className={styles.hint}>
            <Icon name="info" size={14} strokeWidth={2} />
            클러스터를 상자 밖으로 끌어 놓으면 삭제
          </p>

          {/* TODO: 검색 결과가 1개 이상일 때만 표시. 끌어 놓으면 설정에 추가 */}
          <div className={`panel ${styles.dropzone}`}>
            <Icon name="plus" size={16} strokeWidth={2} />
            검색 결과를 여기에 끌어 추가
          </div>
        </div>
      </section>
    </main>
  );
}
