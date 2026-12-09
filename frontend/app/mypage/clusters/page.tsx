import type { Metadata } from "next";
import ClusterSettings from "@/app/mypage/_components/ClusterSettings";

// 와이어프레임: 클러스터 설정
// 클러스터는 손잡이(grip)가 붙은 알약으로 그린다. 끌어서 옮기거나, 눌러서 고른 뒤 추가·삭제 버튼을 누른다(ClusterSettings).
// 와이어프레임에 없던 것: "상자 밖으로 끌어 놓으면 삭제" 안내 문구(끌어서 지우는 방법을 화면에서 알 수 없어서 추가),
// 눌러서 고르기(끌기가 어려운 화면·키보드에서도 쓰게), 설정이 클릭으로 다시 계산된다는 안내.

export const metadata: Metadata = {
  title: "클러스터 설정",
};

export default function ClustersPage() {
  return (
    <main>
      <ClusterSettings />
    </main>
  );
}
