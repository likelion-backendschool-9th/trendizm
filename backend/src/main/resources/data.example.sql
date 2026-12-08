-- 로컬에서 화면을 확인할 때 쓰는 초기 데이터 예시. 이 파일을 복사해 같은 폴더에 data.sql을 만든다 (data.sql은 커밋하지 않는다).
--   backend/src/main/resources 에서: cp data.example.sql data.sql   (Windows: copy data.example.sql data.sql)
-- application.yml의 spring.sql.init.mode=always라서 서버를 켤 때마다 실행된다.
-- 다시 켜도 중복되지 않게 INSERT마다 ON CONFLICT DO NOTHING이나 WHERE NOT EXISTS를 붙인다.
-- 테스트는 이 데이터를 쓰지 않는다. 테스트 데이터는 각 테스트 코드에서 만든다.

-- member: 일반 회원 1명, 관리자 1명. 비밀번호는 둘 다 password123 (BCrypt로 암호화한 값)
INSERT INTO users (email, password, nickname, role, notify, marketing_agreed, status, created_at, updated_at)
VALUES ('user@trendizm.local', '$2a$10$9qKOP9//7zkcA.SIhrCHdepIR9RSn/Whzc7lCtmOVQq1cnXlqupyq', '일반회원', 'USER', TRUE, FALSE, 'ACTIVE', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
       ('admin@trendizm.local', '$2a$10$9qKOP9//7zkcA.SIhrCHdepIR9RSn/Whzc7lCtmOVQq1cnXlqupyq', '관리자', 'ADMIN', TRUE, FALSE, 'ACTIVE', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
ON CONFLICT DO NOTHING;

-- ranking: 순위 카테고리. YouTube 11개, Instagram 9개. 순위 CSV의 category 값(한글 이름)이 title과 같아야 그 줄이 저장된다.
-- YouTube의 title은 YouTube Data API(videoCategories, hl=ko)의 카테고리 이름 그대로다. slug는 API에 없어 영어 이름으로 정했다.
--   파이프라인(python/ranking/youtube/youtube_keyword_pipeline.py의 CATEGORIES)과 같은 순서·이름이다.
-- 미분류(uncategorized)는 순서 번호가 없다(관리자 화면에서 늘 맨 뒤).
-- 플랫폼마다 그 플랫폼의 카테고리가 하나도 없을 때만 넣는다. ON CONFLICT DO NOTHING을 쓰지 않는 이유:
--   관리자 화면('카테고리 편집')에서 지우거나 이름을 바꾼 카테고리가 서버를 다시 켤 때마다 되살아나지 않게 하고,
--   켤 때마다 id 번호를 쓰고 버리지 않게 하기 위해서다(ON CONFLICT도 시퀀스는 넘긴다).
INSERT INTO trend_ranking_categories (platform, sort_order, slug, title)
SELECT v.platform, v.sort_order, v.slug, v.title
FROM (VALUES ('youtube', 1, 'film-animation', '영화/애니메이션'),
             ('youtube', 2, 'vehicles', '자동차'),
             ('youtube', 3, 'music', '음악'),
             ('youtube', 4, 'pets-animals', '반려동물/동물'),
             ('youtube', 5, 'sports', '스포츠'),
             ('youtube', 6, 'gaming', '게임'),
             ('youtube', 7, 'comedy', '코미디'),
             ('youtube', 8, 'entertainment', '엔터테인먼트'),
             ('youtube', 9, 'news-politics', '뉴스/정치'),
             ('youtube', 10, 'howto-style', '노하우/스타일'),
             ('youtube', 11, 'science-technology', '과학기술'),
             ('instagram', 1, 'challenge', '챌린지'),
             ('instagram', 2, 'meme', '밈'),
             ('instagram', 3, 'trend', '유행'),
             ('instagram', 4, 'slang', '유행어'),
             ('instagram', 5, 'food', '음식'),
             ('instagram', 6, 'pet', '반려동물'),
             ('instagram', 7, 'sports', '운동'),
             ('instagram', 8, 'travel', '여행'),
             ('instagram', NULL, 'uncategorized', '미분류'))
         AS v(platform, sort_order, slug, title)
WHERE NOT EXISTS (SELECT 1 FROM trend_ranking_categories c WHERE c.platform = v.platform);

-- member: 가입 후 취향 입력(사용자화 정보) 질문·선택지·회원 정보 항목.
-- db/further-questions.sql과 같은 내용이다(운영에는 그 파일을 배포 뒤 한 번 실행한다). 고칠 때는 두 곳을 같이 고친다
-- (FurtherQuestionSqlTest가 두 파일이 같은지 확인한다).
INSERT INTO further_questions (code, title, hint, multiple, min_select, sort_order)
VALUES
       ('hobbies', '취미는 무엇인가요?', '최소 5개 이상 선택해주세요.', TRUE, 5, 0),
       ('interests', '요즘 관심사는 무엇인가요?', '아래 리스트 중에서 3개 이상 선택해주세요.', TRUE, 3, 1),
       ('platforms', '자주 쓰는 플랫폼은 어디인가요?', '쓰는 곳을 모두 선택해주세요.', TRUE, 1, 2),
       ('formats', '어떤 형식의 콘텐츠를 즐겨 보나요?', '즐겨 보는 형식을 모두 선택해주세요.', TRUE, 1, 3),
       ('genres', '어떤 장르를 좋아하나요?', '3개 이상 선택해주세요.', TRUE, 3, 4),
       ('productCategories', '어떤 물건에 관심이 많나요?', '트렌드 아이템 추천에 쓰여요. 1개 이상 선택해주세요.', TRUE, 1, 5),
       ('ageGroup', '연령대를 알려주세요.', '하나만 선택해주세요.', FALSE, 1, 6),
       ('gender', '성별을 알려주세요.', '하나만 선택해주세요.', FALSE, 1, 7),
       ('mbti', 'MBTI는 무엇인가요?', '후기를 남길 때 나와 비슷한 사람들의 평가를 찾는 데 쓰여요. 하나만 선택해주세요.', FALSE, 1, 8),
       ('occupation', '어떤 일을 하고 있나요?', '가장 가까운 것을 하나만 선택해주세요.', FALSE, 1, 9)
ON CONFLICT DO NOTHING;

INSERT INTO further_question_options (question_id, label, no_answer, sort_order)
SELECT q.id, o.label, o.no_answer, o.sort_order
FROM further_questions q
JOIN (VALUES
         ('hobbies', '독서', FALSE, 0),
         ('hobbies', '요리', FALSE, 1),
         ('hobbies', '사진·영상', FALSE, 2),
         ('hobbies', '그림·창작', FALSE, 3),
         ('hobbies', '공연·전시', FALSE, 4),
         ('hobbies', '운동·스포츠', FALSE, 5),
         ('hobbies', '러닝·등산', FALSE, 6),
         ('hobbies', '게임', FALSE, 7),
         ('hobbies', '여행', FALSE, 8),
         ('hobbies', '쇼핑', FALSE, 9),
         ('hobbies', '수집', FALSE, 10),
         ('hobbies', '캠핑', FALSE, 11),
         ('hobbies', '음악 감상', FALSE, 12),
         ('hobbies', '악기 연주', FALSE, 13),
         ('hobbies', '영화·드라마 감상', FALSE, 14),
         ('hobbies', '맛집 탐방', FALSE, 15),
         ('hobbies', '카페 투어', FALSE, 16),
         ('hobbies', '커뮤니티 활동', FALSE, 17),
         ('hobbies', '반려동물 돌봄', FALSE, 18),
         ('hobbies', 'DIY', FALSE, 19),
         ('interests', '밈·인터넷 문화', FALSE, 0),
         ('interests', '음악', FALSE, 1),
         ('interests', '게임', FALSE, 2),
         ('interests', '영화·드라마', FALSE, 3),
         ('interests', '웹툰', FALSE, 4),
         ('interests', '패션', FALSE, 5),
         ('interests', '뷰티', FALSE, 6),
         ('interests', '음식', FALSE, 7),
         ('interests', '여행', FALSE, 8),
         ('interests', '운동', FALSE, 9),
         ('interests', '반려동물', FALSE, 10),
         ('interests', '인테리어', FALSE, 11),
         ('interests', '테크', FALSE, 12),
         ('interests', '경제·투자', FALSE, 13),
         ('interests', '육아·가족', FALSE, 14),
         ('interests', '책·지식', FALSE, 15),
         ('platforms', 'YouTube', FALSE, 0),
         ('platforms', 'Instagram', FALSE, 1),
         ('platforms', 'TikTok', FALSE, 2),
         ('platforms', 'Threads', FALSE, 3),
         ('platforms', 'X', FALSE, 4),
         ('platforms', '네이버 클립', FALSE, 5),
         ('platforms', 'OTT', FALSE, 6),
         ('platforms', '온라인 커뮤니티', FALSE, 7),
         ('platforms', '기타', FALSE, 8),
         ('formats', '숏폼', FALSE, 0),
         ('formats', '롱폼', FALSE, 1),
         ('formats', '이미지·짤', FALSE, 2),
         ('formats', '글', FALSE, 3),
         ('formats', '웹툰', FALSE, 4),
         ('formats', '라이브 방송', FALSE, 5),
         ('formats', '팟캐스트', FALSE, 6),
         ('genres', '예능', FALSE, 0),
         ('genres', '드라마', FALSE, 1),
         ('genres', '영화', FALSE, 2),
         ('genres', '애니메이션', FALSE, 3),
         ('genres', '스포츠', FALSE, 4),
         ('genres', '게임', FALSE, 5),
         ('genres', '교육·정보', FALSE, 6),
         ('genres', '음악', FALSE, 7),
         ('genres', '웹툰', FALSE, 8),
         ('genres', '브이로그', FALSE, 9),
         ('genres', '먹방·요리', FALSE, 10),
         ('genres', '뉴스·시사', FALSE, 11),
         ('productCategories', '패션', FALSE, 0),
         ('productCategories', '뷰티', FALSE, 1),
         ('productCategories', '인테리어', FALSE, 2),
         ('productCategories', '전자기기', FALSE, 3),
         ('productCategories', '식품', FALSE, 4),
         ('productCategories', '여행 상품', FALSE, 5),
         ('productCategories', '취미 용품', FALSE, 6),
         ('productCategories', '재테크', FALSE, 7),
         ('ageGroup', '10대', FALSE, 0),
         ('ageGroup', '20대 초반', FALSE, 1),
         ('ageGroup', '20대 후반', FALSE, 2),
         ('ageGroup', '30대', FALSE, 3),
         ('ageGroup', '40대', FALSE, 4),
         ('ageGroup', '50대 이상', FALSE, 5),
         ('ageGroup', '선택 안 함', TRUE, 6),
         ('gender', '여성', FALSE, 0),
         ('gender', '남성', FALSE, 1),
         ('gender', '논바이너리', FALSE, 2),
         ('gender', '기타', FALSE, 3),
         ('gender', '응답하지 않음', TRUE, 4),
         ('mbti', 'ISTJ', FALSE, 0),
         ('mbti', 'ISFJ', FALSE, 1),
         ('mbti', 'INFJ', FALSE, 2),
         ('mbti', 'INTJ', FALSE, 3),
         ('mbti', 'ISTP', FALSE, 4),
         ('mbti', 'ISFP', FALSE, 5),
         ('mbti', 'INFP', FALSE, 6),
         ('mbti', 'INTP', FALSE, 7),
         ('mbti', 'ESTP', FALSE, 8),
         ('mbti', 'ESFP', FALSE, 9),
         ('mbti', 'ENFP', FALSE, 10),
         ('mbti', 'ENTP', FALSE, 11),
         ('mbti', 'ESTJ', FALSE, 12),
         ('mbti', 'ESFJ', FALSE, 13),
         ('mbti', 'ENFJ', FALSE, 14),
         ('mbti', 'ENTJ', FALSE, 15),
         ('mbti', '모름·선택 안 함', TRUE, 16),
         ('occupation', '학생', FALSE, 0),
         ('occupation', '취업 준비', FALSE, 1),
         ('occupation', '개발·IT', FALSE, 2),
         ('occupation', '디자인', FALSE, 3),
         ('occupation', '콘텐츠·미디어', FALSE, 4),
         ('occupation', '교육', FALSE, 5),
         ('occupation', '의료·보건', FALSE, 6),
         ('occupation', '금융', FALSE, 7),
         ('occupation', '제조·기술', FALSE, 8),
         ('occupation', '서비스', FALSE, 9),
         ('occupation', '공공', FALSE, 10),
         ('occupation', '영업·마케팅', FALSE, 11),
         ('occupation', '자영업', FALSE, 12),
         ('occupation', '프리랜서', FALSE, 13),
         ('occupation', '기타', FALSE, 14)
     ) AS o(code, label, no_answer, sort_order) ON o.code = q.code
ON CONFLICT DO NOTHING;

INSERT INTO user_profile_attributes (attribute)
SELECT code FROM further_questions
ON CONFLICT DO NOTHING;

-- feed: 클러스터 초기값. 회원 취향 질문(취미·관심사·장르·관심 물건)의 선택지 이름을 클러스터로 넣는다(비공개).
-- 로그인 회원의 피드 목록에 고른 선택지와 이름이 같은 클러스터의 피드를 함께 보여 준다(FeedServiceImpl).
-- 질문 code는 PreferenceQuestions.CODES와 같다(FeedClusterSqlTest가 확인한다).
-- 질문·선택지(db/further-questions.sql)를 넣은 뒤 실행한다. 다시 실행해도 중복되지 않고, 선택지가 늘면 늘어난 것만 넣는다.
-- 운영은 같은 내용의 db/feed-clusters.sql을 배포 뒤 한 번 실행한다(docs/deploy.md).
INSERT INTO clusters (name)
SELECT DISTINCT o.label
FROM further_question_options o
JOIN further_questions q ON q.id = o.question_id
WHERE q.code IN ('hobbies', 'interests', 'genres', 'productCategories')
  AND o.no_answer = FALSE
ON CONFLICT DO NOTHING;
