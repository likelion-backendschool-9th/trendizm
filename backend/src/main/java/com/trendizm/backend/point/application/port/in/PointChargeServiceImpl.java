package com.trendizm.backend.point.application.port.in;

import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.validation.TextPattern;
import com.trendizm.backend.point.application.dto.PointsChargeRefundResponse;
import com.trendizm.backend.point.application.dto.PointsChargesConfirmResponse;
import com.trendizm.backend.point.application.dto.PointsChargesRefundableResponse;
import com.trendizm.backend.point.application.dto.PointsChargesResponse;
import com.trendizm.backend.point.application.exception.PointErrorCode;
import com.trendizm.backend.point.application.port.PointChargeService;
import com.trendizm.backend.point.application.port.out.PointChargeRepository;
import com.trendizm.backend.point.application.port.out.PointHistoryRepository;
import com.trendizm.backend.point.application.port.out.PointLotRepository;
import com.trendizm.backend.point.application.port.out.PointWalletRepository;
import com.trendizm.backend.point.application.port.out.external.PaymentGateway;
import com.trendizm.backend.point.application.port.out.external.PgPayment;
import com.trendizm.backend.point.application.port.out.external.PgWebhook;
import com.trendizm.backend.point.domain.entity.PointCharge;
import com.trendizm.backend.point.domain.entity.PointHistory;
import com.trendizm.backend.point.domain.entity.PointLot;
import com.trendizm.backend.point.domain.entity.PointWallet;
import com.trendizm.backend.point.domain.enums.GrantStatus;
import com.trendizm.backend.point.domain.enums.PointType;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Objects;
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
    /** 환불을 시작하고 이만큼 지나도 환불 중이면 스케줄러가 PG에 다시 조회한다(지금 처리 중인 환불은 건드리지 않게) */
    private static final Duration PENDING_REFUND_GRACE = Duration.ofMinutes(1);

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
    public PointsChargesResponse createCharge(Long userId, int amount) {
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
        return PointsChargesResponse.from(saved);
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public PointsChargesConfirmResponse confirmCharge(Long userId, String orderId) {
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
        return switch (charge.getGrantStatus()) {
            // 환불한 주문도 결제는 됐던 주문이라 그대로 돌려준다
            case GRANTED, REFUNDED -> PointsChargesConfirmResponse.from(charge);
            case PENDING -> throw new BusinessException(PointErrorCode.POINT_CHARGE_NOT_PAID);
            // 결제 취소와 금액 불일치(지급 안 함) 모두 회원에게는 실패로 알린다
            case NOT_GRANTED -> throw new BusinessException(PointErrorCode.POINT_CHARGE_FAILED);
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
     * PAID이고 금액·통화가 같으면 지급(PAID / GRANTED), 금액·통화가 다르면 지급 안 함(PAID / NOT_GRANTED),
     * 취소면 CANCELLED / NOT_GRANTED, 결제 시도 실패나 결제 중이면 그대로(READY / PENDING) 둔다.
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
                    // 결제창 금액을 바꿔 적게 결제한 경우 등. 지급하지 않고, 결제 취소는 관리자가 한다(refundByAdmin)
                    log.error("충전 금액 불일치로 지급 안 함 orderId={} order={} paid={} currency={}",
                            orderId, charge.getAmount(), payment.totalAmount(), payment.currency());
                    charge.markMismatched();
                    return charge;
                }
                charge.markPaid(now());
                PointWallet wallet = lockOrCreateWallet(charge.getUserId());
                wallet.earn(charge.getAmount());
                lotRepository.save(PointLot.paid(charge.getUserId(), charge.getAmount(), charge.getId()));
                historyRepository.save(PointHistory.create(wallet, PointType.CHARGE, charge.getAmount(), charge.getId()));
            } else if (payment.isCancelled()) {
                charge.markCancelled();
            }
            return charge;
        });
    }

    @Override
    public List<PointsChargesRefundableResponse> getRefundableCharges(Long userId) {
        LocalDateTime now = now();
        return chargeRepository.findByUserIdAndGrantStatusAndRefundedAmountAndApprovedAtAfterOrderByApprovedAtDesc(
                        userId, GrantStatus.GRANTED, 0, now.minus(PointCharge.REFUND_PERIOD)).stream()
                .flatMap(charge -> lotRepository.findByChargeId(charge.getId())
                        .filter(lot -> lot.getRemaining() > 0)
                        .map(lot -> toRefundable(charge, lot))
                        .stream())
                .toList();
    }

    /** lot은 그 충전으로 받은 묶음이고, 남은 양이 환불 금액이다 */
    private static PointsChargesRefundableResponse toRefundable(PointCharge charge, PointLot lot) {
        return new PointsChargesRefundableResponse(charge.getId(), PointsChargesResponse.orderName(charge.getAmount()),
                charge.getAmount(), lot.getRemaining(), charge.getApprovedAt(),
                charge.getApprovedAt().plus(PointCharge.REFUND_PERIOD));
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public PointsChargeRefundResponse refund(Long userId, Long chargeId) {
        return PointsChargeRefundResponse.of(processRefund(chargeId, userId, null, null));
    }

    /** 잠그지 않고 읽어 어느 쪽인지 고르고, 각 흐름이 잠근 뒤 다시 확인한다 */
    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public PointsChargesResponse refundByAdmin(Long chargeId, Long adminId, String reason) {
        Objects.requireNonNull(adminId, "adminId");
        if (reason == null || reason.length() > PointCharge.MAX_REFUND_REASON_LENGTH
                || !reason.matches(TextPattern.NO_CONTROL) || !reason.matches(TextPattern.HAS_VISIBLE)) {
            throw new BusinessException(PointErrorCode.POINT_REFUND_REASON_INVALID);
        }
        PointCharge charge = chargeRepository.findById(chargeId)
                .orElseThrow(() -> new BusinessException(PointErrorCode.POINT_CHARGE_NOT_FOUND));
        if (charge.isMismatched()) {
            return processVoid(chargeId, charge.getOrderId(), adminId, reason);
        }
        return processRefund(chargeId, null, adminId, reason);
    }

    /**
     * 환불은 세 단계다. PG 취소(외부 HTTP)를 기다리는 동안 DB 연결과 잠금을 쥐지 않으려고 나눈다.
     * 1. 충전·지갑을 잠그고 남은 포인트를 먼저 빼며 REFUND 내역을 남긴다(묶음 remaining 0, 지갑 차감, 충전에 환불 금액 기록).
     *    빼 둔 포인트는 그사이 쓸 수 없고, 같은 충전을 또 환불하지 못한다. 잔액과 내역은 이때부터 맞는다.
     * 2. PG에 그 금액만큼 일부 취소를 요청한다.
     * 3. 취소가 끝났으면 환불을 마친다(REFUNDED). PG가 거절했으면 포인트를 되돌리고 REFUND_CANCEL 내역을 남긴다.
     *    이미 취소된 결제라고 하면 PG에 다시 조회해 정한다(resolve). 접수만 됐거나(REQUESTED) 응답을 알 수 없으면
     *    취소됐을 수 있어서 환불 중으로 두고, 마무리 스케줄러가 PG에 다시 조회해 정한다.
     * userId가 null이면 관리자 환불이라 회원 확인과 기간 확인을 하지 않고, 처리자(adminId)와 사유를 남긴다.
     */
    private PointsChargesResponse processRefund(Long chargeId, Long userId, Long adminId, String reason) {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        RefundTarget target = tx.execute(status -> reserveRefund(chargeId, userId, adminId, reason));
        return cancelReserved(tx, chargeId, target,
                userId == null ? "관리자 포인트 환불" : "회원 포인트 환불(남은 포인트)", userId == null);
    }

    /**
     * 금액이 달라 지급하지 않은 결제를 관리자가 취소한다. 포인트를 주지 않았으므로 포인트·내역은 건드리지 않고 PG 결제만 취소한다.
     * PG가 실제로 결제한 금액은 주문 금액과 달라서, 먼저 PG에 조회해 취소할 금액을 정한다(트랜잭션 밖).
     * 그 뒤는 환불과 같다: 잠그고 취소할 금액을 잡아 두고 → PG 취소 → 마무리(CANCELLED / NOT_GRANTED) 또는 되돌리기
     */
    private PointsChargesResponse processVoid(Long chargeId, String orderId, Long adminId, String reason) {
        PgPayment payment = paymentGateway.findPayment(orderId)
                .orElseThrow(() -> new BusinessException(PointErrorCode.POINT_REFUND_NOT_ALLOWED));
        // 관리자가 포트원 콘솔에서 먼저 전액 취소한 결제는 PG를 다시 부르지 않고 시스템 안에서만 닫는다
        if (payment.isCancelled() && !payment.cancelPending() && payment.totalAmount() > 0
                && payment.cancelledAmount() == payment.totalAmount() && payment.totalAmount() <= Integer.MAX_VALUE) {
            return closeVoidedOutside(chargeId, (int) payment.cancelledAmount(), adminId, reason);
        }
        // 이미 일부라도 취소된 결제는 취소 금액을 맞출 수 없어 콘솔에서 확인하게 둔다
        if (!payment.isPaid() || payment.cancelledAmount() != 0 || payment.totalAmount() <= 0
                || payment.totalAmount() > Integer.MAX_VALUE) {
            log.error("금액 불일치 결제를 취소할 수 없는 PG 상태 chargeId={} orderId={} pgStatus={} paid={} cancelled={}",
                    chargeId, orderId, payment.status(), payment.totalAmount(), payment.cancelledAmount());
            throw new BusinessException(PointErrorCode.POINT_REFUND_NOT_ALLOWED);
        }
        int paidAmount = (int) payment.totalAmount();
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        RefundTarget target = tx.execute(status -> {
            PointCharge charge = chargeRepository.findByIdForUpdate(chargeId)
                    .orElseThrow(() -> new BusinessException(PointErrorCode.POINT_CHARGE_NOT_FOUND));
            if (!charge.isMismatched() || charge.hasRefund()) {
                throw new BusinessException(PointErrorCode.POINT_REFUND_NOT_ALLOWED);
            }
            charge.startVoid(paidAmount, adminId, reason);
            return new RefundTarget(charge.getOrderId(), paidAmount, paidAmount);
        });
        return cancelReserved(tx, chargeId, target, "관리자 결제 취소(결제 금액 불일치)", true);
    }

    /** PG에서 이미 전액 취소된 금액 불일치 결제를 잠그고 다시 확인한 뒤, 취소 금액과 처리자·사유를 남기고 CANCELLED / NOT_GRANTED로 닫는다 */
    private PointsChargesResponse closeVoidedOutside(Long chargeId, int cancelledAmount, Long adminId, String reason) {
        return new TransactionTemplate(transactionManager).execute(status -> {
            PointCharge charge = chargeRepository.findByIdForUpdate(chargeId)
                    .orElseThrow(() -> new BusinessException(PointErrorCode.POINT_CHARGE_NOT_FOUND));
            if (!charge.isMismatched() || charge.hasRefund()) {
                throw new BusinessException(PointErrorCode.POINT_REFUND_NOT_ALLOWED);
            }
            charge.startVoid(cancelledAmount, adminId, reason);
            charge.completeRefund(now());
            log.info("PG에서 이미 취소된 금액 불일치 결제를 닫음 chargeId={} orderId={} amount={}",
                    chargeId, charge.getOrderId(), cancelledAmount);
            return PointsChargesResponse.from(charge);
        });
    }

    /** 잡아 둔 금액만큼 PG 취소를 요청하고 결과대로 마무리·되돌리기·환불 중으로 둔다(환불과 금액 불일치 결제 취소가 같이 쓴다) */
    private PointsChargesResponse cancelReserved(TransactionTemplate tx, Long chargeId, RefundTarget target, String pgReason,
                                                 boolean byAdmin) {
        boolean completed;
        try {
            completed = paymentGateway.cancelPayment(target.orderId(), target.amount(), target.cancellableAmount(),
                    pgReason, byAdmin);
        } catch (BusinessException e) {
            if (e.getErrorCode() == PointErrorCode.POINT_REFUND_REJECTED) {
                restoreLogged(tx, chargeId, target);
                throw e;
            }
            if (e.getErrorCode() == PointErrorCode.POINT_REFUND_ALREADY_CANCELLED) {
                // 거절이 아니라 이미 취소가 있다는 뜻이라, 실제 취소 금액을 조회해 정한다
                RefundResolution resolution = resolve(tx, chargeId);
                return switch (resolution.outcome()) {
                    case COMPLETED -> resolution.charge();
                    case RESTORED -> throw new BusinessException(PointErrorCode.POINT_REFUND_REJECTED);
                    case PENDING -> throw new BusinessException(PointErrorCode.POINT_PG_UNAVAILABLE);
                };
            }
            log.error("환불 PG 취소 결과를 알 수 없어 환불 중으로 둠(스케줄러가 다시 조회) chargeId={} orderId={} amount={}",
                    chargeId, target.orderId(), target.amount());
            throw e;
        }
        if (!completed) {
            return tx.execute(status -> PointsChargesResponse.from(chargeRepository.findByIdForUpdate(chargeId).orElseThrow()));
        }
        return completeLogged(tx, chargeId, target);
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public PointsChargesResponse resolvePendingRefund(Long chargeId) {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        if (chargeRepository.findById(chargeId).isEmpty()) {
            throw new BusinessException(PointErrorCode.POINT_CHARGE_NOT_FOUND);
        }
        return resolve(tx, chargeId).charge();
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public int resolvePendingRefunds() {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        int resolved = 0;
        List<PointCharge> pending = chargeRepository.findByRefundedAmountGreaterThanAndRefundedAtIsNullAndUpdatedAtBefore(
                0, now().minus(PENDING_REFUND_GRACE));
        for (PointCharge charge : pending) {
            try {
                if (resolve(tx, charge.getId()).outcome() != RefundOutcome.PENDING) {
                    resolved++;
                }
            } catch (RuntimeException e) {
                log.error("환불 중인 충전 마무리 실패 chargeId={}", charge.getId(), e);
            }
        }
        return resolved;
    }

    /**
     * 환불 중인 충전을 PG에 조회한 취소 금액으로 정한다. 환불 중이 아니면 그대로 둔다.
     * - 취소 금액 = 환불 금액: 같은 환불이 끝났다(응답만 못 받았거나 접수 뒤 처리됨) → 마무리
     * - 취소 금액 0이고 처리 중인 취소도 없음: 취소된 것이 없다 → 포인트 되돌리기(REFUND_CANCEL)
     * - 그 밖(금액이 다름, 아직 처리 중, 조회 실패): 환불 중으로 두고 기록을 남긴다(금액이 다르면 관리자가 판단)
     */
    private RefundResolution resolve(TransactionTemplate tx, Long chargeId) {
        PointCharge charge = tx.execute(status -> chargeRepository.findByIdForUpdate(chargeId).orElseThrow());
        if (!charge.isRefundPending()) {
            return new RefundResolution(RefundOutcome.PENDING, PointsChargesResponse.from(charge));
        }
        RefundTarget target = new RefundTarget(charge.getOrderId(), charge.getRefundedAmount(), charge.getAmount());
        PgPayment payment;
        try {
            payment = paymentGateway.findPayment(charge.getOrderId()).orElse(null);
        } catch (RuntimeException e) {
            payment = null;
        }
        if (payment == null) {
            log.error("환불 중인 충전의 PG 결제를 조회하지 못해 환불 중으로 둠 chargeId={} orderId={} amount={}",
                    chargeId, target.orderId(), target.amount());
            return new RefundResolution(RefundOutcome.PENDING, PointsChargesResponse.from(charge));
        }
        if (payment.cancelledAmount() == target.amount()) {
            return new RefundResolution(RefundOutcome.COMPLETED, completeLogged(tx, chargeId, target));
        }
        if (payment.cancelledAmount() == 0 && !payment.cancelPending()) {
            return new RefundResolution(RefundOutcome.RESTORED, restoreLogged(tx, chargeId, target));
        }
        log.error("환불 중인 충전의 PG 취소 금액이 달라 환불 중으로 둠(관리자 확인 필요) chargeId={} orderId={} amount={} "
                + "pgCancelled={} pgCancelPending={}", chargeId, target.orderId(), target.amount(),
                payment.cancelledAmount(), payment.cancelPending());
        return new RefundResolution(RefundOutcome.PENDING, PointsChargesResponse.from(charge));
    }

    /** PG 취소 뒤 마무리. 실패하면 돈은 돌려줬는데 기록이 환불 중으로 남으므로 찾을 수 있게 남긴다 */
    private PointsChargesResponse completeLogged(TransactionTemplate tx, Long chargeId, RefundTarget target) {
        try {
            return tx.execute(status -> completeRefund(chargeId));
        } catch (RuntimeException e) {
            log.error("PG 취소 뒤 환불 마무리 실패(관리자 확인 필요) chargeId={} orderId={} amount={}",
                    chargeId, target.orderId(), target.amount(), e);
            throw e;
        }
    }

    /** PG가 취소하지 않았을 때 포인트 되돌리기. 실패하면 포인트만 빠진 채 남으므로 찾을 수 있게 남긴다 */
    private PointsChargesResponse restoreLogged(TransactionTemplate tx, Long chargeId, RefundTarget target) {
        try {
            return tx.execute(status -> restoreRefund(chargeId));
        } catch (RuntimeException e) {
            log.error("PG 취소 거절 뒤 포인트 되돌리기 실패(관리자 확인 필요) chargeId={} orderId={} amount={}",
                    chargeId, target.orderId(), target.amount(), e);
            throw e;
        }
    }

    private RefundTarget reserveRefund(Long chargeId, Long userId, Long adminId, String reason) {
        PointCharge charge = chargeRepository.findByIdForUpdate(chargeId)
                .filter(found -> userId == null || found.getUserId().equals(userId))
                .orElseThrow(() -> new BusinessException(PointErrorCode.POINT_CHARGE_NOT_FOUND));
        if (charge.getGrantStatus() != GrantStatus.GRANTED || charge.hasRefund()) {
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
        charge.startRefund(amount, adminId, reason);
        historyRepository.save(PointHistory.create(wallet, PointType.REFUND, amount, charge.getId()));
        return new RefundTarget(charge.getOrderId(), amount, charge.getAmount());
    }

    /**
     * 빼 둔 포인트를 되돌리고 REFUND_CANCEL(+) 내역을 남긴다. 충전 → 지갑 순서로 잠근다.
     * 금액 불일치 결제 취소는 포인트를 뺀 적이 없어서 취소 전 상태로만 되돌린다
     */
    private PointsChargesResponse restoreRefund(Long chargeId) {
        PointCharge charge = chargeRepository.findByIdForUpdate(chargeId).orElseThrow();
        if (charge.getGrantStatus() != GrantStatus.GRANTED) {
            charge.cancelRefund();
            return PointsChargesResponse.from(charge);
        }
        int amount = charge.getRefundedAmount();
        PointWallet wallet = walletRepository.findByUserIdForUpdate(charge.getUserId()).orElseThrow();
        lotRepository.findByChargeId(chargeId).orElseThrow().restore(amount);
        wallet.earn(amount);
        charge.cancelRefund();
        historyRepository.save(PointHistory.create(wallet, PointType.REFUND_CANCEL, amount, charge.getId()));
        return PointsChargesResponse.from(charge);
    }

    /** 내역은 포인트를 뺄 때(1단계) 이미 남겼으므로 상태만 바꾼다(금액 불일치 결제 취소는 내역이 없다) */
    private PointsChargesResponse completeRefund(Long chargeId) {
        PointCharge charge = chargeRepository.findByIdForUpdate(chargeId).orElseThrow();
        charge.completeRefund(now());
        return PointsChargesResponse.from(charge);
    }

    /** 환불할 PG 결제와 금액. cancellableAmount는 지금 PG에서 취소할 수 있어야 하는 금액(아직 취소한 적 없으니 결제 금액 전체) */
    private record RefundTarget(String orderId, int amount, int cancellableAmount) {
    }

    private enum RefundOutcome { COMPLETED, RESTORED, PENDING }

    private record RefundResolution(RefundOutcome outcome, PointsChargesResponse charge) {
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
