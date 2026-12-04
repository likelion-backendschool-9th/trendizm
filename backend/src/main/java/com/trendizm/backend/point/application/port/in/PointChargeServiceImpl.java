package com.trendizm.backend.point.application.port.in;

import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.point.application.dto.PointChargeResponse;
import com.trendizm.backend.point.application.exception.PointErrorCode;
import com.trendizm.backend.point.application.port.PointChargeService;
import com.trendizm.backend.point.application.port.out.PaymentGateway;
import com.trendizm.backend.point.application.port.out.PgPayment;
import com.trendizm.backend.point.application.port.out.PgWebhook;
import com.trendizm.backend.point.application.port.out.PointChargeRepository;
import com.trendizm.backend.point.application.port.out.PointHistoryRepository;
import com.trendizm.backend.point.application.port.out.PointWalletRepository;
import com.trendizm.backend.point.domain.entity.PointCharge;
import com.trendizm.backend.point.domain.entity.PointHistory;
import com.trendizm.backend.point.domain.entity.PointWallet;
import com.trendizm.backend.point.domain.enums.PointType;
import java.time.LocalDateTime;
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
    private final PaymentGateway paymentGateway;
    private final PlatformTransactionManager transactionManager;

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
            case PAID -> PointChargeResponse.from(charge);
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
                charge.markPaid(LocalDateTime.now());
                PointWallet wallet = lockOrCreateWallet(charge.getUserId());
                wallet.earn(charge.getAmount());
                historyRepository.save(PointHistory.create(wallet, PointType.CHARGE, charge.getAmount(), charge.getId()));
            } else if (payment.isCancelled()) {
                charge.markFailed();
            }
            return charge;
        });
    }

    /** PointServiceImpl과 같다. 지갑이 없으면 만들고(ON CONFLICT DO NOTHING) 잠가서 가져온다 */
    private PointWallet lockOrCreateWallet(Long userId) {
        walletRepository.insertIfAbsent(userId);
        return walletRepository.findByUserIdForUpdate(userId)
                .orElseThrow(() -> new IllegalStateException("지갑을 만들지 못했습니다. userId=" + userId));
    }
}
