-- feed: 클러스터 초기값. 회원 취향 질문(취미·관심사·장르·관심 물건)의 선택지 이름을 클러스터로 넣는다(비공개).
-- 로그인 회원의 피드 목록에 고른 선택지와 이름이 같은 클러스터의 피드를 함께 보여 준다(FeedServiceImpl).
-- 질문 code는 PreferenceQuestions.CODES와 같다(FeedClusterSqlTest가 확인한다).
-- 질문·선택지(db/further-questions.sql)를 넣은 뒤 실행한다. 다시 실행해도 중복되지 않고, 선택지가 늘면 늘어난 것만 넣는다.
-- 로컬은 data.example.sql에 같은 내용이 있다.
INSERT INTO clusters (name)
SELECT DISTINCT o.label
FROM further_question_options o
JOIN further_questions q ON q.id = o.question_id
WHERE q.code IN ('hobbies', 'interests', 'genres', 'productCategories')
  AND o.no_answer = FALSE
ON CONFLICT DO NOTHING;
