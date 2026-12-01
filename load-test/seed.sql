-- 부하 테스트용 데이터. 로컬 DB에만 넣는다(운영 DB에 넣지 않는다).
-- 백엔드를 한 번 켜서 테이블을 만든 뒤 실행한다(README 참고). 다시 실행해도 중복되지 않는다.
-- 지울 때는 cleanup.sql
--   회원 1,000명: loadtest0001@load.test ~ loadtest1000@load.test, 비밀번호 password123 (data.example.sql과 같은 BCrypt 값)
--   밈 문서 50,000개: 출처 https://load.test/meme/{번호}. 단어는 짧은 음절 조합이라 같은 단어가 여러 출처에 있다
--   의견 150,000개: 문서마다 3개

INSERT INTO users (email, password, nickname, role, notify, marketing_agreed, status, created_at, updated_at)
SELECT 'loadtest' || lpad(i::text, 4, '0') || '@load.test',
       '$2a$10$9qKOP9//7zkcA.SIhrCHdepIR9RSn/Whzc7lCtmOVQq1cnXlqupyq',
       'lt' || lpad(i::text, 4, '0'), 'USER', TRUE, FALSE, 'ACTIVE', now(), now()
FROM generate_series(1, 1000) AS i
ON CONFLICT DO NOTHING;

-- 단어: 20개 음절 중 2~3개를 이어 붙인다(예: 킹받, 갓생럭). 키워드 검색(LIKE '%킹%')이 여러 문서에 걸리게 한다
INSERT INTO memes (word, source_url, title, thumbnail, status, user_id, created_at)
SELECT w.word,
       'https://load.test/meme/' || i,
       '부하 테스트 문서 ' || i,
       NULL,
       'PUBLIC',
       (SELECT min(id) FROM users WHERE email LIKE '%@load.test') + (i % 1000),
       now() - (i || ' minutes')::interval
FROM generate_series(1, 50000) AS i
CROSS JOIN LATERAL (
    SELECT s[1 + i % 20] || s[1 + (i / 20) % 20] || CASE WHEN i % 3 = 0 THEN s[1 + (i / 400) % 20] ELSE '' END AS word
    FROM (SELECT ARRAY['갓','생','킹','받','네','알','잘','딱','깔','센','점','메','추','폼','미','쳤','럭','키','비','짤'] AS s) syllables
) AS w
ON CONFLICT DO NOTHING;

INSERT INTO meme_interpretations (meme_id, user_id, meaning, content, agree_count, disagree_count, status, created_at, updated_at)
SELECT m.id,
       (SELECT min(id) FROM users WHERE email LIKE '%@load.test') + ((m.id * 3 + n) % 1000),
       m.word || '의 뜻 ' || n,
       m.word || '은(는) 부하 테스트용 설명입니다. 의견 ' || n || '번. 실제 서비스 글 길이에 맞추려고 문장을 조금 길게 씁니다.',
       (m.id * n) % 50,
       (m.id + n) % 10,
       'PUBLIC', now(), now()
FROM memes m
CROSS JOIN generate_series(1, 3) AS n
WHERE m.source_url LIKE 'https://load.test/meme/%'
  AND NOT EXISTS (SELECT 1 FROM meme_interpretations e WHERE e.meme_id = m.id);

-- 조회에 쓰는 칼럼만 통계를 모은다. 테이블 전체(긴 본문 content 포함)를 하면 1분 넘게 걸린다
ANALYZE users (id, email);
ANALYZE memes (id, word, status, user_id, created_at);
ANALYZE meme_interpretations (meme_id, user_id, agree_count, disagree_count, status, created_at);

SELECT (SELECT count(*) FROM users WHERE email LIKE '%@load.test') AS users,
       (SELECT count(*) FROM memes WHERE source_url LIKE 'https://load.test/meme/%') AS memes,
       (SELECT count(*) FROM meme_interpretations i JOIN memes m ON m.id = i.meme_id
         WHERE m.source_url LIKE 'https://load.test/meme/%') AS interpretations;
