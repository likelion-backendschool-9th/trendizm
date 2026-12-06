package com.trendizm.backend.point.application.port.in;

import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.point.application.dto.PointChargeResponse;
import com.trendizm.backend.point.application.dto.RefundableCharge;
import com.trendizm.backend.point.application.exception.PointErrorCode;
import com.trendizm.backend.point.application.port.PointChargeService;
import com.trendizm.backend.point.application.port.out.PaymentGateway;
import com.trendizm.backend.point.application.port.out.PgPayment;
import com.trendizm.backend.point.application.port.out.PgWebhook;
import com.trendizm.backend.point.application.port.out.PointChargeRepository;
import com.trendizm.backend.point.application.port.out.PointHistoryRepository;
import com.trendizm.backend.point.application.port.out.PointLotRepository;
import com.trendizm.backend.point.application.port.out.PointWalletRepository;
import com.trendizm.backend.point.domain.entity.PointCharge;
import com.trendizm.backend.point.domain.entity.PointHistory;
import com.trendizm.backend.point.domain.entity.PointLot;
import com.trendizm.backend.point.domain.entity.PointWallet;
import com.trendizm.backend.point.domain.enums.ChargeStatus;
import com.trendizm.backend.point.domain.enums.PointType;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 결제 확인과 웹훅은 PG 조회(외부 HTTP)를 트랜잭션 밖에서 먼저 하고, 그 결과로 짧은 트랜잭션에서 주문을 잠그고 처리한다.
 * PG 응답을 기다리는 동안 DB 연결과 행 잠금을 쥐고 있지 않게 하기 위해서다.
 * 같은 클래스의 @Transactional 메서드를 안에서 부르면 적용되지 않아서 TransactionTemplate으로 묶는다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PointChargeServiceImpl implements PointChargeService {

    static final int MIN_AMOUNT = 1_000;
    static final int MAX_AMOUNT = 100_000;
    static final int AMOUNT_UNIT = 1_000;
    private static final String ORDER_ID_PREFIX = "point-";

    private final PointChargeRepository chargeRepository;
    private final PointWalletRepository walletRepository;
    private final PointHistoryRepository historyRepository;
    private final PointLotRepository lotRepository;
    private final PaymentGateway paymentGateway;
    private final PlatformTransactionManager transactionManager;
    private final Clock clock;

    /** 사전 등록(외부 HTTP)을 트랜잭션 밖에서 먼저 하고 주문은 짧게 저장한다. 저장에 실패해도 사전 등록만 남아 해가 없다 */
    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public PointChargeResponse createCharge(Long userId, int amount) {
        if (amount < MIN_AMOUNT || amount > MAX_AMOUNT || amount % AMOUNT_UNIT != 0) {
            throw new BusinessException(PointErrorCode.POINT_CHARGE_INVALID_AMOUNT);
        }
        if (!paymentGateway.isConfigured()) {
            throw new BusinessException(PointErrorCode.POINT_PG_UNAVAILABLE);
        }
        // 추측할 수 없게 무작위로 만든다(다른 회원의 주문 번호를 맞혀 확인을 부를 수 없게). 확인은 주문한 회원만 할 수 있다
        String orderId = ORDER_ID_PREFIX + UUID.randomUUID();
        // 금액을 미리 알려 두면 결제창 금액을 바꾼 결제는 포트원이 막는다. 결제 뒤 금액 대조(apply)는 2차 방어로 둔다
        paymentGateway.preRegister(orderId, amount);
        PointCharge saved = new TransactionTemplate(transactionManager)
                .execute(status -> chargeRepository.save(PointCharge.create(userId, orderId, amount)));
        return PointChargeResponse.from(saved);
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public PointChargeResponse confirmCharge(Long userId, String orderId) {
        PointCharge charge = chargeRepository.findByOrderId(orderId)
                .filter(found -> found.getUserId().equals(userId))
                .orElseThrow(() -> new BusinessException(PointErrorCode.POINT_CHARGE_NOT_FOUND));
        if (charge.isReady()) {
            PgPayment payment = paymentGateway.findPayment(orderId)
                    .orElseThrow(() -> new BusinessException(PointErrorCode.POINT_CHARGE_NOT_PAID));
            charge = apply(orderId, payment);
            // 결제 시도 실패는 주문을 READY로 두지만(같은 주문으로 다시 결제 가능) 화면에는 실패로 알린다
            if (charge.isReady() && payment.isAttemptFailed()) {
                throw new BusinessException(PointErrorCode.POINT_CHARGE_FAILED);
            }
        }
        return switch (charge.getStatus()) {
            // 환불한 주문도 결제는 됐던 주문이라 그대로 돌려준다
            case PAID, REFUNDED -> PointChargeResponse.from(charge);
            case READY -> throw new BusinessException(PointErrorCode.POINT_CHARGE_NOT_PAID);
            case FAILED -> throw new BusinessException(PointErrorCode.POINT_CHARGE_FAILED);
        };
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void handleWebhook(byte[] body, String webhookId, String webhookTimestamp, String webhookSignature) {
        paymentGateway.readWebhook(new PgWebhook(body, webhookId, webhookTimestamp, webhookSignature))
                // 우리 주문이 아닌 결제(다른 서비스·테스트 결제)는 무시한다
                .flatMap(chargeRepository::findByOrderId)
                .filter(PointCharge::isReady)
                .ifPresent(charge -> paymentGateway.findPayment(charge.getOrderId())
                        .ifPresent(payment -> apply(charge.getOrderId(), payment)));
    }

    /**
     * PG에 조회한 결제로 주문을 처리한다. 주문을 잠근 뒤 아직 READY일 때만 바꾸므로, 결제 확인과 웹훅이 동시에 와도 한 번만 지급한다.
     * PAID이고 금액·통화가 같으면 지급, 취소면 FAILED, 결제 시도 실패나 결제 중이면 READY로 둔다.
     * 포트원은 같은 paymentId로 다시 결제할 수 있어서, 시도 실패로 주문을 끝내면 다시 결제에 성공해도 지급하지 못한다.
     */
    private PointCharge apply(String orderId, PgPayment payment) {
        return new TransactionTemplate(transactionManager).execute(status -> {
            PointCharge charge = chargeRepository.findByOrderIdForUpdate(orderId)
                    .orElseThrow(() -> new IllegalStateException("충전 주문이 없습니다. orderId=" + orderId));
            if (!charge.isReady()) {
                return charge;
            }
            if (payment.isPaid()) {
                if (payment.totalAmount() != charge.getAmount() || !payment.isKrw()) {
                    // 결제창 금액을 바꿔 적게 결제한 경우 등. 지급하지 않고, 결제 취소는 관리자가 한다(환불 기능에서 처리)
                    log.error("충전 금액 불일치로 지급 안 함 orderId={} order={} paid={} currency={}",
                            orderId, charge.getAmount(), payment.totalAmount(), payment.currency());
                    charge.markFailed();
                    return charge;
                }
                charge.markPaid(now());
                PointWallet wallet = lockOrCreateWallet(charge.getUserId());
                wallet.earn(charge.getAmount());
                lotRepository.save(PointLot.paid(charge.getUserId(), charge.getAmount(), charge.getId()));
                historyRepository.save(PointHistory.create(wallet, PointType.CHARGE, charge.getAmount(), charge.getId()));
            } else if (payment.isCancelled()) {
                charge.markFailed();
            }
            return charge;
        });
    }

    @Override
    public List<RefundableCharge> getRefundableCharges(Long userId) {
        LocalDateTime now = now();
        return chargeRepository.findByUserIdAndStatusAndRefundedAmountAndApprovedAtAfterOrderByApprovedAtDesc(
                        userId, ChargeStatus.PAID, 0, now.minus(PointCharge.REFUND_PERIOD)).stream()
                .flatMap(charge -> lotRepository.findByChargeId(charge.getId())
                        .filter(lot -> lot.getRemaining() > 0)
                        .map(lot -> RefundableCharge.of(charge, lot))
                        .stream())
                .toList();
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public PointChargeResponse refund(Long userId, Long chargeId) {
        return processRefund(chargeId, userId);
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public PointChargeResponse refundByAdmin(Long chargeId) {
        return processRefund(chargeId, null);
    }

    /**
     * 환불은 세 단계다. PG 취소(외부 HTTP)를 기다리는 동안 DB 연결과 잠금을 쥐지 않으려고 나눈다.
     * 1. 충전·지갑을 잠그고 남은 포인트를 먼저 빼 둔다(묶음 remaining 0, 지갑 차감, 충전에 환불 금액 기록).
     *    빼 둔 포인트는 그사이 쓸 수 없고, 같은 충전을 또 환불하지 못한다.
     * 2. PG에 그 금액만큼 일부 취소를 요청한다.
     * 3. 성공하면 환불을 마치고 REFUND 내역을 남긴다. PG가 거절하면 빼 둔 포인트를 되돌린다.
     *    PG 응답을 알 수 없으면(연결 실패) 취소됐을 수 있어서 되돌리지 않고 환불 중으로 둔다(관리자가 확인).
     * userId가 null이면 관리자 환불이라 회원 확인과 기간 확인을 하지 않는다.
     */
    private PointChargeResponse processRefund(Long chargeId, Long userId) {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        RefundTarget target = tx.execute(status -> reserveRefund(chargeId, userId));
        try {
            paymentGateway.cancelPayment(target.orderId(), target.amount(), target.cancellableAmount(),
                    userId == null ? "관리자 포인트 환불" : "회원 포인트 환불(남은 포인트)", userId == null);
        } catch (BusinessException e) {
            if (e.getErrorCode() == PointErrorCode.POINT_REFUND_REJECTED) {
                tx.executeWithoutResult(status -> restoreRefund(chargeId));
            } else {
                log.error("환불 PG 취소 결과를 알 수 없어 환불 중으로 둠(관리자 확인 필요) chargeId={} orderId={} amount={}",
                        chargeId, target.orderId(), target.amount());
            }
            throw e;
        }
        return tx.execute(status -> completeRefund(chargeId));
    }

    private RefundTarget reserveRefund(Long chargeId, Long userId) {
        PointCharge charge = chargeRepository.findByIdForUpdate(chargeId)
                .filter(found -> userId == null || found.getUserId().equals(userId))
                .orElseThrow(() -> new BusinessException(PointErrorCode.POINT_CHARGE_NOT_FOUND));
        if (charge.getStatus() != ChargeStatus.PAID || charge.hasRefund()) {
            throw new BusinessException(PointErrorCode.POINT_REFUND_NOT_ALLOWED);
        }
        if (userId != null && !charge.isWithin(PointCharge.REFUND_PERIOD, now())) {
            throw new BusinessException(PointErrorCode.POINT_REFUND_PERIOD_EXPIRED);
        }
        // 충전 → 지갑 순서로 잠근다(결제 확인 apply와 같은 순서)
        PointWallet wallet = walletRepository.findByUserIdForUpdate(charge.getUserId())
                .orElseThrow(() -> new BusinessException(PointErrorCode.POINT_REFUND_NOTHING));
        PointLot lot = lotRepository.findByChargeId(chargeId)
                .orElseThrow(() -> new BusinessException(PointErrorCode.POINT_REFUND_NOTHING));
        int amount = Math.min(lot.getRemaining(), wallet.getBalance());
        if (amount <= 0) {
            throw new BusinessException(PointErrorCode.POINT_REFUND_NOTHING);
        }
        lot.use(amount);
        wallet.deduct(amount);
        charge.startRefund(amount);
        return new RefundTarget(charge.getOrderId(), amount, charge.getAmount());
    }

    private void restoreRefund(Long chargeId) {
        PointCharge charge = chargeRepository.findByIdForUpdate(chargeId).orElseThrow();
        int amount = charge.getRefundedAmount();
        PointWallet wallet = walletRepository.findByUserIdForUpdate(charge.getUserId()).orElseThrow();
        lotRepository.findByChargeId(chargeId).orElseThrow().restore(amount);
        wallet.earn(amount);
        charge.cancelRefund();
    }

    private PointChargeResponse completeRefund(Long chargeId) {
        PointCharge charge = chargeRepository.findByIdForUpdate(chargeId).orElseThrow();
        PointWallet wallet = walletRepository.findByUserIdForUpdate(charge.getUserId()).orElseThrow();
        charge.completeRefund(now());
        historyRepository.save(PointHistory.create(wallet, PointType.REFUND, charge.getRefundedAmount(), charge.getId()));
        return PointChargeResponse.from(charge);
    }

    /** 환불할 PG 결제와 금액. cancellableAmount는 지금 PG에서 취소할 수 있어야 하는 금액(아직 취소한 적 없으니 결제 금액 전체) */
    private record RefundTarget(String orderId, int amount, int cancellableAmount) {
    }

    /** created_at(LocalDateTime.now)과 같은 시간대로 비교한다 */
    private LocalDateTime now() {
        return LocalDateTime.ofInstant(clock.instant(), ZoneId.systemDefault());
    }

    /** PointServiceImpl과 같다. 지갑이 없으면 만들고(ON CONFLICT DO NOTHING) 잠가서 가져온다 */
    private PointWallet lockOrCreateWallet(Long userId) {
        walletRepository.insertIfAbsent(userId);
        return walletRepository.findByUserIdForUpdate(userId)
                .orElseThrow(() -> new IllegalStateException("지갑을 만들지 못했습니다. userId=" + userId));
    }
}
