import Icon from "@/components/Icon";

type RatingImageProps = {
  src: string | null;
  alt: string;
};

// 콘텐츠 포스터(3:4). 관리자가 등록한 외부 이미지 주소라 next/image의 허용 도메인 설정을 쓸 수 없어서 <img>를 쓴다.
// 폭은 놓이는 칸(목록 72px, 상세 140px)이 정하고, 높이는 비율로 정해진다.
// 이미지가 없으면 회색 칸에 그림 아이콘을 보여 준다.
export default function RatingImage({ src, alt }: RatingImageProps) {
  if (!src) {
    return (
      <span aria-hidden className="b-thumb b-thumb-poster">
        <Icon name="image" />
      </span>
    );
  }
  return (
    <span className="b-thumb b-thumb-poster">
      {/* eslint-disable-next-line @next/next/no-img-element */}
      <img src={src} alt={alt} />
    </span>
  );
}
