-- 포인트 DB 안전장치 (#9). 코드에서도 막고 있는 규칙을 DB에서 한 번 더 막는다.
-- - 지갑 잔액은 0 이상 (point_wallets.balance >= 0). 코드: 지갑 행을 잠그고 잔액을 확인한 뒤 뺀다
-- - 충전 한 건에 포인트 지급은 한 번 (point_histories의 CHARGE는 charge_id마다 하나). 코드: 충전 주문 행을 잠그고 PENDING일 때만 지급
-- - 후기 하나에 보상은 한 번 (point_histories의 REWARD는 rating_id마다 하나). 코드: 보상 내역이 있는지 확인한 뒤 지급
-- 운영은 ddl-auto: update라 이런 규칙(CHECK, 부분 유니크)이 자동으로 생기지 않아서 직접 실행한다. 실행 방법은 docs/deploy.md '포인트 DB 안전장치'.
-- 운영 적용: 2026-12-09 (실행 전에 어기는 데이터가 0건인 것 확인).
-- 다시 실행해도 된다(이미 있으면 건너뛴다). DB를 새로 만들었으면 서버를 한 번 켜서 테이블이 생긴 뒤 실행한다.
-- 로컬·테스트(H2)에는 넣지 않는다. 테스트는 코드의 검사로 같은 규칙을 확인한다.

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'ck_point_wallets_balance_non_negative') THEN
        ALTER TABLE point_wallets ADD CONSTRAINT ck_point_wallets_balance_non_negative CHECK (balance >= 0);
    END IF;
END $$;

CREATE UNIQUE INDEX IF NOT EXISTS uk_point_histories_charge_once ON point_histories (charge_id) WHERE type = 'CHARGE';
CREATE UNIQUE INDEX IF NOT EXISTS uk_point_histories_reward_once ON point_histories (rating_id) WHERE type = 'REWARD';
