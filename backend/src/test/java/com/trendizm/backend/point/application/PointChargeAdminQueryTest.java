package com.trendizm.backend.point.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;

import com.trendizm.backend.admin.application.dto.AdminPointsChargesResponse;
import com.trendizm.backend.admin.application.port.AdminPointService;
import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.member.application.port.out.MemberRepository;
import com.trendizm.backend.member.domain.entity.Member;
import com.trendizm.backend.point.application.dto.PointChargeAdminDetailResponse;
import com.trendizm.backend.point.application.dto.PointChargeAdminItemResponse;
import com.trendizm.backend.point.application.dto.AdminPointsStatsResponse;
import com.trendizm.backend.point.application.port.PointChargeQueryService;
import com.trendizm.backend.point.application.exception.PointErrorCode;
import com.trendizm.backend.point.application.port.out.external.PaymentGateway;
import com.trendizm.backend.point.application.port.out.external.PgPayment;
import com.trendizm.backend.point.application.port.out.PointChargeRepository;
import com.trendizm.backend.point.application.port.out.PointLotRepository;
import com.trendizm.backend.point.domain.entity.PointCharge;
import com.trendizm.backend.point.domain.entity.PointLot;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;

@SpringBootTest
@Sql(statements = {
        "DELETE FROM point_lots",
        "DELETE FROM point_histories",
        "DELETE FROM point_wallets",
        "DELETE FROM point_charges",
        "DELETE FROM users WHERE email LIKE 'p220-%'"
}, executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
@DisplayName("관리자 충전 조회")
class PointChargeAdminQueryTest {

    private static final long NOBODY = 8_000L;

    @Autowired
    private PointChargeQueryService queryService;

    @Autowired
    private AdminPointService adminPointService;

    @Autowired
    private PointChargeRepository chargeRepository;

    @Autowired
    private PointLotRepository lotRepository;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private Clock clock;

    @MockitoBean
    private PaymentGateway paymentGateway;

    private LocalDateTime monthStart;

    @BeforeEach
    void setUp() {
        monthStart = LocalDateTime.ofInstant(clock.instant(), ZoneId.systemDefault())
                .toLocalDate().withDayOfMonth(1).atStartOfDay();
        given(paymentGateway.cancelPayment(anyString(), anyInt(), anyInt(), anyString(), anyBoolean())).willReturn(true);
    }

    @Test
    @DisplayName("필터 다섯 개가 겹치지 않고, 결제 대기는 어디에도 나오지 않는다")
    void 필터() {
        Long previous = paid(NOBODY, "p220-prev", 1_000, monthStart.minusSeconds(1)).getId();
        Long granted = paid(NOBODY, "p220-granted", 2_000, monthStart).getId();
        Long refunded = refunded(NOBODY, "p220-refunded", 3_000, monthStart, monthStart).getId();
        Long refunding = refunding(NOBODY, "p220-refunding", 500, monthStart.minusSeconds(1)).getId();
        Long notGranted = mismatched(NOBODY, "p220-mismatch", 1_000).getId();
        Long voiding = voiding(NOBODY, "p220-voiding", 1_000, 400).getId();
        Long cancelled = cancelled(NOBODY, "p220-cancelled", 1_000).getId();
        Long ready = chargeRepository.save(PointCharge.create(NOBODY, "p220-ready", 1_000)).getId();

        Set<Long> all = ids("all");
        Set<Long> grantedIds = ids("granted");
        Set<Long> refundingIds = ids("refunding");
        Set<Long> refundedIds = ids("refunded");
        Set<Long> notGrantedIds = ids("not_granted");

        assertThat(all).containsExactlyInAnyOrder(previous, granted, refunded, refunding, notGranted, voiding, cancelled);
        assertThat(all).doesNotContain(ready);
        assertThat(grantedIds).containsExactlyInAnyOrder(previous, granted);
        assertThat(refundingIds).containsExactlyInAnyOrder(refunding, voiding);
        assertThat(refundedIds).containsExactly(refunded);
        assertThat(notGrantedIds).containsExactlyInAnyOrder(notGranted, cancelled);
        assertThat(grantedIds).doesNotContainAnyElementsOf(refundingIds);
        assertThat(grantedIds).doesNotContainAnyElementsOf(refundedIds);
        assertThat(grantedIds).doesNotContainAnyElementsOf(notGrantedIds);
        assertThat(refundingIds).doesNotContainAnyElementsOf(refundedIds);
        assertThat(refundingIds).doesNotContainAnyElementsOf(notGrantedIds);
        assertThat(refundedIds).doesNotContainAnyElementsOf(notGrantedIds);
        assertThat(ids("granted")).doesNotContain(ready);
        assertThat(ids("refunding")).doesNotContain(ready);
        assertThat(ids("refunded")).doesNotContain(ready);
        assertThat(ids("not_granted")).doesNotContain(ready);
    }

    @Test
    @DisplayName("주문번호 일부, 닉네임, 이메일로 찾고, 앞뒤의 보이지 않는 글자는 지운다. 필터가 아니면 400")
    void 검색() {
        Member nick = memberRepository.save(Member.create("p220-nick@test.com", "encoded", "포인트검색", false));
        Member mail = memberRepository.save(Member.create("p220-mail@test.com", "encoded", "메일회원", false));
        paid(nick.getId(), "p220-order-nick", 1_000, monthStart);
        paid(mail.getId(), "p220-order-mail", 1_000, monthStart);
        Long byOrder = paid(NOBODY, "p220-order-key", 1_000, monthStart).getId();

        assertThat(adminPointService.getCharges("all", "order-key", 0, 20).charges().content())
                .extracting(row -> row.id()).containsExactly(byOrder);
        assertThat(adminPointService.getCharges("all", "\u00A0order-key\u200B", 0, 20).charges().content())
                .extracting(row -> row.id()).containsExactly(byOrder);
        assertThat(adminPointService.getCharges("all", "포인트검", 0, 20).charges().content())
                .extracting(row -> row.nickname()).containsExactly("포인트검색");
        assertThat(adminPointService.getCharges("all", "p220-mail", 0, 20).charges().content())
                .extracting(row -> row.nickname()).containsExactly("메일회원");

        assertThat(adminPointService.getCharges("all", "p220-mail", 0, 20).memberSearchTruncated()).isFalse();

        assertThatThrownBy(() -> adminPointService.getCharges("ready", null, 0, 20))
                .isInstanceOf(BusinessException.class)
                .extracting(error -> ((BusinessException) error).getErrorCode())
                .isEqualTo(PointErrorCode.POINT_CHARGE_FILTER_INVALID);
    }

    @Test
    @DisplayName("이번 달 경계 이전 금액은 현황에 넣지 않고, 환불 중·취소 필요는 목록과 같은 기준이다")
    void 현황() {
        paid(NOBODY, "p220-stat-prev", 1_000, monthStart.minusSeconds(1));
        paid(NOBODY, "p220-stat-now", 2_000, monthStart);
        refunded(NOBODY, "p220-stat-refunded", 3_000, monthStart, monthStart);
        refunding(NOBODY, "p220-stat-refunding", 500, monthStart.minusSeconds(1));
        mismatched(NOBODY, "p220-stat-mismatch", 1_000);
        // 금액 불일치 결제 취소는 이번 달에 끝났어도 환불 금액에 넣지 않는다(충전 금액에도 없으므로)
        PointCharge voided = voiding(NOBODY, "p220-stat-voided", 1_000, 1_000);
        jdbcTemplate.update("UPDATE point_charges SET refunded_at = ?, payment_status = 'CANCELLED' WHERE id = ?",
                monthStart.plusSeconds(1), voided.getId());
        voiding(NOBODY, "p220-stat-voiding", 1_000, 400);
        chargeRepository.save(PointCharge.create(NOBODY, "p220-stat-ready", 1_000));

        AdminPointsStatsResponse stats = queryService.getStats();

        assertThat(stats.monthlyChargeAmount()).isEqualTo(5_000);
        assertThat(stats.monthlyRefundAmount()).isEqualTo(3_000);
        assertThat(stats.refundingCount()).isEqualTo(2);
        assertThat(stats.cancelRequiredCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("환불할 수 있는 금액은 지급됐으면 min(남은 포인트, 지갑 잔액), 지급 안 됨이면 아직 취소되지 않은 결제 금액이다")
    void 환불_가능_금액() {
        PointCharge spent = paid(NOBODY, "p220-spent", 1_000, monthStart);
        PointLot lot = PointLot.paid(NOBODY, 1_000, spent.getId());
        lot.use(300);
        lotRepository.save(lot);
        wallet(NOBODY, 2_000);
        PointCharge mismatched = mismatched(NOBODY, "p220-paid-real", 1_000);
        given(paymentGateway.findPayment("p220-paid-real"))
                .willReturn(Optional.of(new PgPayment("p220-paid-real", "PAID", 500, "KRW")));

        assertThat(queryService.getCharge(spent.getId()).refundableAmount()).isEqualTo(700);
        assertThat(queryService.getCharge(mismatched.getId()).refundableAmount()).isEqualTo(500);

        // 실제 환불처럼 지갑 잔액이 더 적으면 잔액까지만
        jdbcTemplate.update("UPDATE point_wallets SET balance = 400 WHERE user_id = ?", NOBODY);
        assertThat(queryService.getCharge(spent.getId()).refundableAmount()).isEqualTo(400);

        // 포트원에서 이미 (일부라도) 취소됐거나 결제가 없으면 취소할 돈이 없어 0(다시 열어도 같다)
        given(paymentGateway.findPayment("p220-paid-real"))
                .willReturn(Optional.of(new PgPayment("p220-paid-real", "PARTIAL_CANCELLED", 500, "KRW", 200, false)));
        assertThat(queryService.getCharge(mismatched.getId()).refundableAmount()).isZero();
        given(paymentGateway.findPayment("p220-paid-real")).willReturn(Optional.empty());
        assertThat(queryService.getCharge(mismatched.getId()).refundableAmount()).isZero();

        // PG에 연결하지 못해도 상세는 주고, 환불할 수 있는 금액만 비운다
        given(paymentGateway.findPayment("p220-paid-real"))
                .willThrow(new BusinessException(PointErrorCode.POINT_PG_UNAVAILABLE));
        PointChargeAdminDetailResponse unknown = queryService.getCharge(mismatched.getId());
        assertThat(unknown.orderId()).isEqualTo("p220-paid-real");
        assertThat(unknown.refundableAmount()).isNull();
    }

    @Test
    @DisplayName("관리자 환불은 처리한 관리자와 사유를 충전에 남긴다")
    void 관리자_환불() {
        Member payer = memberRepository.save(Member.create("p220-payer@test.com", "encoded", "결제회원", false));
        Member admin = memberRepository.save(Member.create("p220-admin@test.com", "encoded", "관리자", false));
        PointCharge charge = paid(payer.getId(), "p220-refund-api", 1_000, monthStart);
        jdbcTemplate.update("""
                insert into point_wallets (user_id, balance, version, created_at, updated_at)
                values (?, 1000, 0, current_timestamp, current_timestamp)
                """, payer.getId());
        lotRepository.save(PointLot.paid(payer.getId(), 1_000, charge.getId()));

        adminPointService.refund(charge.getId(), admin.getId(), "중복 결제 문의");

        assertThat(jdbcTemplate.queryForMap(
                "select refunded_by, refund_reason, grant_status from point_charges where id = ?", charge.getId()))
                .containsEntry("REFUNDED_BY", admin.getId())
                .containsEntry("REFUND_REASON", "중복 결제 문의")
                .containsEntry("GRANT_STATUS", "REFUNDED");
    }

    @Test
    @DisplayName("닉네임·이메일에 걸린 회원이 100명 이상이면 최근 가입한 100명만 찾고 잘렸다고 알린다")
    void 회원_검색_상한() {
        List<Member> saved = new ArrayList<>();
        for (int i = 0; i < 101; i++) {
            saved.add(memberRepository.save(Member.create("p220-many" + i + "@test.com", "encoded", "p220많은" + i, false)));
        }
        Long newestCharge = paid(saved.getLast().getId(), "p220-many-newest", 1_000, monthStart).getId();
        Long oldestCharge = paid(saved.getFirst().getId(), "p220-many-oldest", 1_000, monthStart).getId();

        AdminPointsChargesResponse found = adminPointService.getCharges("all", "p220많은", 0, 20);

        assertThat(found.memberSearchTruncated()).isTrue();
        assertThat(found.charges().content()).extracting(row -> row.id()).contains(newestCharge).doesNotContain(oldestCharge);
    }

    private void wallet(long userId, int balance) {
        jdbcTemplate.update("INSERT INTO point_wallets (user_id, balance, version, created_at, updated_at)"
                + " VALUES (?, ?, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)", userId, balance);
    }

    private Set<Long> ids(String filter) {
        List<PointChargeAdminItemResponse> rows = queryService.search(filter, null, List.of(), 0, 20).content();
        assertThat(rows).hasSizeLessThanOrEqualTo(20);
        return rows.stream().map(PointChargeAdminItemResponse::id).collect(Collectors.toSet());
    }

    private PointCharge paid(long userId, String orderId, int amount, LocalDateTime approvedAt) {
        PointCharge charge = PointCharge.create(userId, orderId, amount);
        charge.markPaid(approvedAt);
        return chargeRepository.save(charge);
    }

    private PointCharge refunded(long userId, String orderId, int amount, LocalDateTime approvedAt, LocalDateTime refundedAt) {
        PointCharge charge = paid(userId, orderId, amount, approvedAt);
        charge.startRefund(amount, 1L, "환불");
        charge.completeRefund(refundedAt);
        return chargeRepository.save(charge);
    }

    private PointCharge refunding(long userId, String orderId, int amount, LocalDateTime approvedAt) {
        PointCharge charge = paid(userId, orderId, amount, approvedAt);
        charge.startRefund(amount, 1L, "진행");
        return chargeRepository.save(charge);
    }

    private PointCharge mismatched(long userId, String orderId, int amount) {
        PointCharge charge = PointCharge.create(userId, orderId, amount);
        charge.markMismatched();
        return chargeRepository.save(charge);
    }

    private PointCharge voiding(long userId, String orderId, int amount, int paidAmount) {
        PointCharge charge = mismatched(userId, orderId, amount);
        charge.startVoid(paidAmount, 1L, "취소 중");
        return chargeRepository.save(charge);
    }

    private PointCharge cancelled(long userId, String orderId, int amount) {
        PointCharge charge = PointCharge.create(userId, orderId, amount);
        charge.markCancelled();
        return chargeRepository.save(charge);
    }
}
