import MypageShell, {
  type MypageMenuItem,
} from "@/app/mypage/_components/MypageShell";

// 마이페이지 왼쪽 메뉴(좁은 화면에서는 본문 위의 탭 줄). 첫 번째 항목이 마이페이지 홈이다.
const MENU: MypageMenuItem[] = [
  {
    label: "내 활동",
    href: "/mypage",
    icon: "user",
    description: "내 프로필과 활동 내역을 한곳에서 관리합니다.",
    subpages: [
      {
        label: "최근 본 밈",
        href: "/mypage/recent",
        description: "최근에 본 밈 문서를 최신순으로 모아봅니다.",
      },
    ],
  },
  {
    label: "저장한 콘텐츠",
    href: "/mypage/saved",
    icon: "bookmark",
    description: "저장한 트렌드·평점 콘텐츠와 밈을 모아봅니다.",
  },
  {
    label: "열어본 아이템",
    href: "/mypage/unlocked",
    icon: "unlock",
    description: "100P로 열어 본 추천 아이템을 다시 봅니다.",
  },
  {
    label: "포인트 내역",
    href: "/mypage/points",
    icon: "point",
    description: "포인트를 충전하고 적립·사용 내역을 확인합니다.",
  },
  {
    label: "개인정보 설정",
    href: "/mypage/privacy",
    icon: "lock",
    description: "계정 정보를 확인하고 개인정보를 관리합니다.",
    subpages: [
      {
        label: "사용자화 정보",
        href: "/mypage/further",
        description: "추천에 쓰는 연령대·관심사·취미 같은 정보를 고칩니다.",
      },
      {
        label: "차단한 회원",
        href: "/mypage/blocks",
        description: "트렌드 아이템에서 차단한 회원을 보고 차단을 풉니다.",
      },
      {
        label: "회원 탈퇴",
        href: "/mypage/withdrawal",
        description: "탈퇴하기 전에 안내를 확인하고 비밀번호로 본인임을 확인합니다.",
      },
    ],
  },
  {
    label: "클러스터 설정",
    href: "/mypage/clusters",
    icon: "layers",
    description: "관심 있는 클러스터를 검색하고 피드에 반영할 목록을 정합니다.",
  },
];

export default function MypageLayout({ children }: LayoutProps<"/mypage">) {
  return <MypageShell menu={MENU}>{children}</MypageShell>;
}
