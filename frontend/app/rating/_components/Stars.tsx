type StarsProps = {
  score: number;
};

// 5점 만점 별점. 소수점은 반올림해 별 개수로 보여 준다.
// 채운 별은 노랑, 빈 별은 회색이다(styles/components-b.css의 .b-stars). 크기는 둘러싼 글자 크기를 따르지 않고 12px로 고정이다.
export default function Stars({ score }: StarsProps) {
  const filled = Math.round(score);

  return (
    <span role="img" aria-label={`별점 ${score.toFixed(1)}점`} className="b-stars">
      {[1, 2, 3, 4, 5].map((star) => (
        <span key={star} data-empty={star <= filled ? undefined : ""}>
          ★
        </span>
      ))}
    </span>
  );
}
