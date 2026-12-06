package com.trendizm.backend.point.application.port.in;

import com.trendizm.backend.point.application.port.out.PointHistoryRepository;
import com.trendizm.backend.point.application.port.out.PointLotRepository;
import com.trendizm.backend.point.domain.entity.PointHistory;
import com.trendizm.backend.point.domain.entity.PointLot;
import com.trendizm.backend.point.domain.entity.PointWallet;
import com.trendizm.backend.point.domain.enums.PointLotKind;
import com.trendizm.backend.point.domain.enums.PointType;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;

/**
 * 포인트 묶음(PointLot) 계산. PointServiceImpl이 지갑을 잠근 트랜잭션 안에서 쓴다.
 * 쓰는 순서: FREE를 만료가 빠른 것부터, 그다음 PAID를 먼저 받은 것부터. 같으면 먼저 만든 묶음부터.
 */
@Slf4j
final class PointLots {

    /** 한 번에 읽는 묶음 수. 다 쓴 묶음은 다음 조회에서 빠지므로 매번 첫 쪽을 다시 읽는다 */
    private static final int BATCH = 20;

    private final PointLotRepository lotRepository;
    private final PointHistoryRepository historyRepository;

    PointLots(PointLotRepository lotRepository, PointHistoryRepository historyRepository) {
        this.lotRepository = lotRepository;
        this.historyRepository = historyRepository;
    }

    /**
     * 회원의 묶음에서 amount만큼 쓰는 순서대로 뺀다. 지갑 잔액은 호출한 쪽이 이미 뺐다.
     * FREE(만료 빠른 순, 만료된 것은 제외) → PAID(먼저 받은 순)로, DB에서 정렬한 묶음을 필요한 만큼만 읽는다
     * (적립을 많이 받은 회원도 결제 비용이 늘지 않게). 묶음이 모자라면(옮기기 전 잔액 등) 뺄 수 있는 만큼만 빼고 경고를 남긴다
     */
    void use(Long userId, int amount, LocalDateTime now) {
        int left = amount;
        left = useFrom(left, () -> lotRepository
                .findByUserIdAndKindAndExpiresAtAfterAndRemainingGreaterThanOrderByExpiresAtAscIdAsc(
                        userId, PointLotKind.FREE, now, 0, PageRequest.of(0, BATCH)));
        left = useFrom(left, () -> lotRepository
                .findByUserIdAndKindAndRemainingGreaterThanOrderByIdAsc(userId, PointLotKind.PAID, 0, PageRequest.of(0, BATCH)));
        if (left > 0) {
            log.warn("포인트 묶음이 잔액보다 적음 userId={} amount={} missing={}", userId, amount, left);
        }
    }

    /** 다 쓴 묶음은 remaining이 0이 되어 다음 조회(자동 flush 뒤)에서 빠지므로, 첫 쪽을 다시 읽으며 남은 양을 뺀다 */
    private static int useFrom(int amount, Supplier<List<PointLot>> nextBatch) {
        int left = amount;
        while (left > 0) {
            List<PointLot> lots = nextBatch.get();
            if (lots.isEmpty()) {
                break;
            }
            for (PointLot lot : lots) {
                left -= lot.use(left);
                if (left == 0) {
                    break;
                }
            }
        }
        return left;
    }

    /** 만료된 FREE 묶음을 모두 소멸시키고(지갑 차감, EXPIRE 내역) 소멸한 양을 돌려준다. 지갑은 잠겨 있어야 한다 */
    int expire(PointWallet wallet, LocalDateTime now) {
        int expired = 0;
        for (PointLot lot : lotRepository.findByUserIdAndKindAndExpiresAtLessThanEqualAndRemainingGreaterThan(
                wallet.getUserId(), PointLotKind.FREE, now, 0)) {
            int amount = Math.min(lot.takeAll(), wallet.getBalance());
            if (amount <= 0) {
                continue;
            }
            wallet.deduct(amount);
            historyRepository.save(PointHistory.create(wallet, PointType.EXPIRE, amount, lot.getId()));
            expired += amount;
        }
        return expired;
    }

    /**
     * 내역을 처음부터 다시 계산해 묶음을 만들고 남은 양 합을 돌려준다(기존 잔액 옮기기).
     * CHARGE → PAID, EARN·REWARD → FREE(받은 날 + 1년), UNLOCK → 쓰는 순서대로 빼기, REFUND → 그 충전 묶음에서 빼기,
     * EXPIRE → 그 묶음을 비우기
     */
    int rebuild(Long userId, List<PointHistory> histories) {
        Map<Long, PointLot> paidByCharge = new HashMap<>();
        Map<Long, PointLot> byId = new HashMap<>();
        for (PointHistory history : histories) {
            int amount = Math.abs(history.getAmount());
            switch (history.getType()) {
                case CHARGE -> paidByCharge.put(history.getChargeId(),
                        lotRepository.save(PointLot.paid(userId, amount, history.getChargeId())));
                case EARN, REWARD -> {
                    PointLot lot = lotRepository.save(PointLot.free(userId, amount, history.getCreatedAt()));
                    byId.put(lot.getId(), lot);
                }
                case UNLOCK -> use(userId, amount, history.getCreatedAt());
                case REFUND -> {
                    PointLot lot = paidByCharge.get(history.getChargeId());
                    if (lot != null) {
                        lot.use(amount);
                    }
                }
                case REFUND_CANCEL -> {
                    PointLot lot = paidByCharge.get(history.getChargeId());
                    if (lot != null) {
                        lot.restore(amount);
                    }
                }
                case EXPIRE -> {
                    PointLot lot = byId.get(history.getLotId());
                    if (lot != null) {
                        lot.takeAll();
                    }
                }
            }
        }
        return lotRepository.findByUserIdAndRemainingGreaterThanOrderByIdAsc(userId, 0).stream()
                .mapToInt(PointLot::getRemaining)
                .sum();
    }
}
