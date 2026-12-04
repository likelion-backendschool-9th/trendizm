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
