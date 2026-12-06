package com.trendizm.backend.point.application.port.in;

import com.trendizm.backend.point.application.port.out.PointHistoryRepository;
import com.trendizm.backend.point.application.port.out.PointLotRepository;
import com.trendizm.backend.point.domain.entity.PointHistory;
import com.trendizm.backend.point.domain.entity.PointLot;
import com.trendizm.backend.point.domain.entity.PointWallet;
import com.trendizm.backend.point.domain.enums.PointType;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;

/**
 * 포인트 묶음(PointLot) 계산. PointServiceImpl·PointChargeServiceImpl이 지갑을 잠근 트랜잭션 안에서 쓴다.
 * 쓰는 순서: FREE를 만료가 빠른 것부터, 그다음 PAID를 먼저 받은 것부터. 같으면 먼저 만든 묶음부터.
 */
@Slf4j
final class PointLots {

    /** 쓰는 순서. FREE가 먼저고, FREE끼리는 만료 시각, PAID끼리는 id(받은 순서) */
    static final Comparator<PointLot> USE_ORDER = Comparator
            .comparing((PointLot lot) -> lot.isFree() ? 0 : 1)
            .thenComparing(lot -> lot.isFree() ? lot.getExpiresAt() : LocalDateTime.MIN)
            .thenComparing(PointLot::getId, Comparator.nullsLast(Comparator.naturalOrder()));

    private final PointLotRepository lotRepository;
    private final PointHistoryRepository historyRepository;

    PointLots(PointLotRepository lotRepository, PointHistoryRepository historyRepository) {
        this.lotRepository = lotRepository;
        this.historyRepository = historyRepository;
    }

    /**
     * 회원의 묶음에서 amount만큼 쓰는 순서대로 뺀다. 지갑 잔액은 호출한 쪽이 이미 뺐다.
     * 만료된 FREE 묶음은 건너뛴다(먼저 expire를 부른다). 묶음이 모자라면(옮기기 전 잔액 등) 뺄 수 있는 만큼만 빼고 경고를 남긴다
     */
    void use(Long userId, int amount, LocalDateTime now) {
        List<PointLot> lots = lotRepository.findByUserIdAndRemainingGreaterThanOrderByIdAsc(userId, 0).stream()
                .filter(lot -> !lot.isExpired(now))
                .sorted(USE_ORDER)
                .toList();
        int left = amount;
        for (PointLot lot : lots) {
            if (left == 0) {
                break;
            }
            left -= lot.use(left);
        }
        if (left > 0) {
            log.warn("포인트 묶음이 잔액보다 적음 userId={} amount={} missing={}", userId, amount, left);
        }
    }

    /** 만료된 FREE 묶음을 모두 소멸시키고(지갑 차감, EXPIRE 내역) 소멸한 양을 돌려준다. 지갑은 잠겨 있어야 한다 */
    int expire(PointWallet wallet, LocalDateTime now) {
        int expired = 0;
        for (PointLot lot : lotRepository.findByUserIdAndRemainingGreaterThanOrderByIdAsc(wallet.getUserId(), 0)) {
            if (!lot.isExpired(now)) {
                continue;
            }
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
