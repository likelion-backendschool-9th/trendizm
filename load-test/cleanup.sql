-- seed.sql로 넣은 부하 테스트 데이터를 지운다(로컬 DB). 테스트는 조회와 로그인만 해서 다른 테이블에는 남는 데이터가 없다.
DELETE FROM meme_interpretations
WHERE meme_id IN (SELECT id FROM memes WHERE source_url LIKE 'https://load.test/meme/%');
DELETE FROM memes WHERE source_url LIKE 'https://load.test/meme/%';
DELETE FROM users WHERE email LIKE '%@load.test';
