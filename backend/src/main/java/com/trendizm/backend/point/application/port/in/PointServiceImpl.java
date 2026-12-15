package com.trendizm.backend.point.application.port.in;

import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.point.application.dto.PointBalanceResponse;
import com.trendizm.backend.point.application.dto.PointHistoryResponse;
import com.trendizm.backend.point.application.dto.UnlockPaymentCommand;
import com.trendizm.backend.point.application.exception.PointErrorCode;
import com.trendizm.backend.point.application.port.PointHistoryFilter;
import com.trendizm.backend.point.application.port.PointService;
import com.trendizm.backend.point.application.port.out.PointHistoryRepository;
import com.trendizm.backend.point.application.port.out.PointLotRepository;
import com.trendizm.backend.point.application.port.out.PointWalletRepository;
import com.trendizm.backend.point.domain.entity.PointHistory;
import com.trendizm.backend.point.domain.entity.PointLot;
import com.trendizm.backend.point.domain.entity.PointWallet;
import com.trendizm.backend.point.domain.enums.PointType;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 잔액을 바꾸는 메서드는 지갑 행을 잠근 뒤(findByUserIdForUpdate) 바꾸고, 같은 트랜잭션에서 내역을 남긴다.
 * 다른 도메인이 호출하면 호출한 쪽의 트랜잭션에 함께 묶인다.
 * 받은 포인트는 묶음(PointLot)으로도 남긴다: 적립·보상은 FREE(1년), 충전은 PAID(PointChargeServiceImpl).
 * 쓸 때는 지갑과 함께 묶음에서도 빼고(PointLots.use), 1년이 지난 FREE 묶음은 소멸(EXPIRE)시킨다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PointServiceImpl implements PointService {

    private static final Sort LATEST_FIRST = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));

    private final PointWalletRepository walletRepository;
    private final PointHistoryRepository historyRepository;
    private final PointLotRepository lotRepository;
    private final PlatformTransactionManager transactionManager;
    private final Clock clock;

    @Override
    public PointBalanceResponse getBalance(Long userId) {
        return walletRepository.findByUserId(userId)
                .map(PointBalanceResponse::from)
                .orElseGet(PointBalanceResponse::empty);
    }

    @Override
    public PageResponse<PointHistoryResponse> getHistories(Long userId, PointHistoryFilter filter, int page, int size) {
        return PageResponse.from(
                historyRepository.findByUserIdAndTypeIn(userId, typesOf(filter), PageRequest.of(page, size, LATEST_FIRST)),
                PointHistoryResponse::from);
    }

    @Override
    @Transactional
    public void payForUnlock(UnlockPaymentCommand command) {
        validate(command);
        Long payerId = command.payerId();
        Long earnerId = command.earnerId();
        boolean earns = command.earnAmount() > 0;

        // 교착 상태를 막으려고 지갑을 항상 회원 id가 작은 쪽부터 잠근다
        Set<Long> userIds = new TreeSet<>();
        userIds.add(payerId);
        if (earns) {
            userIds.add(earnerId);
        }
        Map<Long, PointWallet> wallets = new HashMap<>();
        for (Long userId : userIds) {
            PointWallet wallet = earns && userId.equals(earnerId)
                    ? lockOrCreateWallet(userId)
                    : walletRepository.findByUserIdForUpdate(userId).orElse(null);
            wallets.put(userId, wallet);
        }

        // 잠근 뒤에 확인해야 같은 열람을 동시에 결제하는 요청도 한 번만 통과한다
        if (historyRepository.existsByItemUnlockIdAndType(command.itemUnlockId(), PointType.UNLOCK)) {
            throw new BusinessException(PointErrorCode.POINT_ALREADY_PAID);
        }

        PointWallet payer = wallets.get(payerId);
        LocalDateTime now = now();
        // 만료된 무료 포인트는 쓰기 전에 소멸시킨다. 스케줄러가 돌기 전이라도 만료된 포인트로 결제하지 않게 한다
        if (payer != null) {
            pointLots().expire(payer, now);
        }
        if (payer == null || !payer.canDeduct(command.price())) {
            throw new BusinessException(PointErrorCode.INSUFFICIENT_POINT_BALANCE);
        }
        payer.deduct(command.price());
        pointLots().use(payer.getUserId(), command.price(), now);
        historyRepository.save(PointHistory.create(payer, PointType.UNLOCK, command.price(), command.itemUnlockId()));

        if (earns) {
            PointWallet earner = wallets.get(earnerId);
            earner.earn(command.earnAmount());
            lotRepository.save(PointLot.free(earnerId, command.earnAmount(), now));
            historyRepository.save(PointHistory.create(earner, PointType.EARN, command.earnAmount(), command.itemUnlockId()));
        }
    }

    @Override
    @Transactional
    public void rewardForReview(Long userId, Long ratingId, int amount) {
        if (userId == null || ratingId == null || amount <= 0) {
            throw new IllegalArgumentException(
                    "보상 값이 올바르지 않습니다. userId=" + userId + ", ratingId=" + ratingId + ", amount=" + amount);
        }
        PointWallet wallet = lockOrCreateWallet(userId);
        // 지갑을 잠근 뒤에 확인해서, 같은 후기 보상이 동시에 들어와도 한 번만 지급한다
        if (historyRepository.existsByRatingIdAndType(ratingId, PointType.REWARD)) {
            return;
        }
        wallet.earn(amount);
        lotRepository.save(PointLot.free(userId, amount, now()));
        historyRepository.save(PointHistory.create(wallet, PointType.REWARD, amount, ratingId));
    }

    /** 회원마다 짧은 트랜잭션에서 지갑을 잠그고 소멸시킨다. 한 회원이 실패해도 다른 회원은 계속한다 */
    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public int expireDuePoints() {
        LocalDateTime now = now();
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        int expired = 0;
        for (Long userId : lotRepository.findExpiredUserIds(now)) {
            try {
                Integer amount = tx.execute(status -> walletRepository.findByUserIdForUpdate(userId)
                        .map(wallet -> pointLots().expire(wallet, now))
                        .orElse(0));
                expired += amount == null ? 0 : amount;
            } catch (RuntimeException e) {
                log.error("무료 포인트 소멸 실패 userId={}", userId, e);
            }
        }
        return expired;
    }

    /**
     * 묶음 테이블이 생기기 전에 받은 잔액을 묶음으로 옮긴다. 대상(잔액이 있는데 묶음이 없는 지갑)을 쿼리 하나로 고르고,
     * 그 지갑만 내역을 처음부터 다시 계산한다. 다 옮긴 뒤에는 쿼리 한 번으로 끝난다.
     * 충전은 PAID, 적립·보상은 FREE(받은 날 + 1년)로 만들고, 사용·환불·소멸은 쓸 때와 같은 순서로 뺀다.
     * 계산한 남은 양 합이 지갑 잔액과 다르면 그 회원은 옮기지 않고 경고를 남긴다(되돌림).
     */
    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public int migrateLegacyBalances() {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        int migrated = 0;
        for (Long userId : walletRepository.findUserIdsWithBalanceAndNoLots()) {
            try {
                Boolean done = tx.execute(status -> {
                    PointWallet wallet = walletRepository.findByUserIdForUpdate(userId).orElseThrow();
                    if (lotRepository.existsByUserId(userId)) {
                        return false;
                    }
                    int remaining = pointLots().rebuild(userId, historyRepository.findByUserIdOrderByIdAsc(userId));
                    if (remaining != wallet.getBalance()) {
                        log.warn("기존 잔액을 묶음으로 옮기지 못함(합이 다름) userId={} balance={} lots={}",
                                userId, wallet.getBalance(), remaining);
                        status.setRollbackOnly();
                        return false;
                    }
                    return true;
                });
                if (Boolean.TRUE.equals(done)) {
                    migrated++;
                }
            } catch (RuntimeException e) {
                log.error("기존 잔액을 묶음으로 옮기지 못함 userId={}", userId, e);
            }
        }
        return migrated;
    }

    private PointLots pointLots() {
        return new PointLots(lotRepository, historyRepository);
    }

    /** created_at(LocalDateTime.now)과 같은 시간대로 비교한다 */
    private LocalDateTime now() {
        return LocalDateTime.ofInstant(clock.instant(), ZoneId.systemDefault());
    }

    /**
     * 지갑이 없으면 먼저 만들고(INSERT ... ON CONFLICT DO NOTHING), 잠가서 가져온다.
     * 같은 회원의 첫 지갑을 동시에 만들어도, 늦은 쪽은 아무것도 하지 않고 만들어진 지갑을 잠근다.
     */
    private PointWallet lockOrCreateWallet(Long userId) {
        walletRepository.insertIfAbsent(userId);
        return walletRepository.findByUserIdForUpdate(userId)
                .orElseThrow(() -> new IllegalStateException("지갑을 만들지 못했습니다. userId=" + userId));
    }

    private static void validate(UnlockPaymentCommand command) {
        if (command.payerId() == null || command.earnerId() == null || command.itemUnlockId() == null
                || command.price() <= 0 || command.earnAmount() < 0) {
            throw new IllegalArgumentException("열람 결제 값이 올바르지 않습니다. " + command);
        }
    }

    private static Set<PointType> typesOf(PointHistoryFilter filter) {
        return switch (filter == null ? PointHistoryFilter.ALL : filter) {
            case ALL -> EnumSet.allOf(PointType.class);
            case EARN -> EnumSet.of(PointType.EARN, PointType.REWARD);
            case USE -> EnumSet.of(PointType.UNLOCK, PointType.EXPIRE);
            case CHARGE -> EnumSet.of(PointType.CHARGE, PointType.REFUND, PointType.REFUND_CANCEL);
        };
    }
}
