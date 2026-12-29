
package com.ledgerflow.core.payment;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(
        replace = AutoConfigureTestDatabase.Replace.NONE
)
@Import(PaymentQueryService.class)
class PaymentQueryServiceTest {

    @Autowired
    private PaymentQueryService paymentQueryService;

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final List<UUID> merchantIds = new ArrayList<>();

    @AfterEach
    void cleanup() {

        for (UUID merchantId : merchantIds) {

            jdbcTemplate.update("""
                    DELETE FROM payment.payment_events
                    WHERE payment_id IN (
                        SELECT id FROM payment.payments
                        WHERE merchant_id = ?
                    )
                    """, merchantId);

            jdbcTemplate.update("""
                    DELETE FROM payment.idempotency_keys
                    WHERE merchant_id = ?
                    """, merchantId);

            jdbcTemplate.update("""
                    DELETE FROM payment.payments
                    WHERE merchant_id = ?
                    """, merchantId);

            jdbcTemplate.update("""
                    DELETE FROM merchant.merchants
                    WHERE id = ?
                    """, merchantId);
        }
    }

    // Existing payment detail tests

    @Test
    void shouldReturnPaymentDetailsWithEventHistory() {

        UUID merchantId = createMerchant();
        Payment payment = createPayment(merchantId);

        insertEvent(
                payment.getId(),
                null,
                "CREATED",
                "Payment created",
                "SYSTEM",
                "2026-12-01T10:00:00Z"
        );

        insertEvent(
                payment.getId(),
                "CREATED",
                "AUTHORIZED",
                "Bank authorization successful",
                "SYSTEM",
                "2026-12-01T10:01:00Z"
        );

        Optional<PaymentDetailsResponse> result =
                paymentQueryService.getPayment(
                        payment.getId(),
                        merchantId
                );

        assertThat(result).isPresent();

        PaymentDetailsResponse response = result.orElseThrow();

        assertThat(response.paymentId()).isEqualTo(payment.getId());
        assertThat(response.amountMinor()).isEqualTo(50000);
        assertThat(response.currency()).isEqualTo("INR");
        assertThat(response.events()).hasSize(2);

        assertThat(response.events().get(0).toStatus())
                .isEqualTo(PaymentStatus.CREATED);

        assertThat(response.events().get(1).toStatus())
                .isEqualTo(PaymentStatus.AUTHORIZED);
    }

    @Test
    void shouldNotReturnPaymentBelongingToAnotherMerchant() {

        UUID merchantA = createMerchant();
        UUID merchantB = createMerchant();

        Payment payment = createPayment(merchantA);

        Optional<PaymentDetailsResponse> result =
                paymentQueryService.getPayment(
                        payment.getId(),
                        merchantB
                );

        assertThat(result).isEmpty();
    }

    @Test
    void shouldReturnEventsInChronologicalOrder() {

        UUID merchantId = createMerchant();
        Payment payment = createPayment(merchantId);

        insertEvent(
                payment.getId(),
                "AUTHORIZED",
                "CAPTURED",
                "Payment captured",
                "SYSTEM",
                "2026-12-01T10:03:00Z"
        );

        insertEvent(
                payment.getId(),
                null,
                "CREATED",
                "Payment created",
                "SYSTEM",
                "2026-12-01T10:00:00Z"
        );

        insertEvent(
                payment.getId(),
                "CREATED",
                "AUTHORIZED",
                "Payment authorized",
                "SYSTEM",
                "2026-12-01T10:01:00Z"
        );

        PaymentDetailsResponse response =
                paymentQueryService.getPayment(
                        payment.getId(),
                        merchantId
                ).orElseThrow();

        assertThat(response.events())
                .extracting(PaymentEventResponse::toStatus)
                .containsExactly(
                        PaymentStatus.CREATED,
                        PaymentStatus.AUTHORIZED,
                        PaymentStatus.CAPTURED
                );
    }

    @Test
    void shouldReturnEmptyEventListWhenPaymentHasNoEvents() {

        UUID merchantId = createMerchant();
        Payment payment = createPayment(merchantId);

        PaymentDetailsResponse response =
                paymentQueryService.getPayment(
                        payment.getId(),
                        merchantId
                ).orElseThrow();

        assertThat(response.events()).isEmpty();
    }

    @Test
    void shouldReturnEmptyWhenPaymentDoesNotExist() {

        UUID merchantId = createMerchant();

        Optional<PaymentDetailsResponse> result =
                paymentQueryService.getPayment(
                        UUID.randomUUID(),
                        merchantId
                );

        assertThat(result).isEmpty();
    }

    // New payment listing tests

    @Test
    void shouldReturnPaymentsWithPagination() {

        UUID merchantId = createMerchant();

        Payment payment1 = createPayment(merchantId);
        Payment payment2 = createPayment(merchantId);
        Payment payment3 = createPayment(merchantId);

        setCreatedAt(payment1, "2026-12-01T10:00:00Z");
        setCreatedAt(payment2, "2026-12-01T10:01:00Z");
        setCreatedAt(payment3, "2026-12-01T10:02:00Z");

        PaymentPageResponse firstPage =
                paymentQueryService.listPayments(
                        merchantId,
                        null,
                        null,
                        null,
                        PageRequest.of(0, 2)
                );

        assertThat(firstPage.payments()).hasSize(2);
        assertThat(firstPage.totalElements()).isEqualTo(3);
        assertThat(firstPage.totalPages()).isEqualTo(2);
        assertThat(firstPage.page()).isZero();
        assertThat(firstPage.last()).isFalse();

        assertThat(firstPage.payments())
                .extracting(PaymentSummaryResponse::paymentId)
                .containsExactly(
                        payment3.getId(),
                        payment2.getId()
                );

        PaymentPageResponse secondPage =
                paymentQueryService.listPayments(
                        merchantId,
                        null,
                        null,
                        null,
                        PageRequest.of(1, 2)
                );

        assertThat(secondPage.payments()).hasSize(1);
        assertThat(secondPage.last()).isTrue();
        assertThat(secondPage.payments().get(0).paymentId())
                .isEqualTo(payment1.getId());
    }

    @Test
    void shouldFilterPaymentsByStatus() {

        UUID merchantId = createMerchant();

        Payment capturedPayment = createPayment(merchantId);
        Payment createdPayment = createPayment(merchantId);

        capturedPayment.setStatus(PaymentStatus.CAPTURED);

        paymentRepository.saveAndFlush(capturedPayment);

        PaymentPageResponse response =
                paymentQueryService.listPayments(
                        merchantId,
                        PaymentStatus.CAPTURED,
                        null,
                        null,
                        PageRequest.of(0, 20)
                );

        assertThat(response.payments()).hasSize(1);
        assertThat(response.payments().get(0).paymentId())
                .isEqualTo(capturedPayment.getId());

        assertThat(response.payments().get(0).status())
                .isEqualTo(PaymentStatus.CAPTURED);
    }

    @Test
    void shouldFilterPaymentsByDateRange() {

        UUID merchantId = createMerchant();

        Payment beforeRange = createPayment(merchantId);
        Payment insideRange = createPayment(merchantId);
        Payment atEndBoundary = createPayment(merchantId);

        setCreatedAt(beforeRange, "2026-12-01T09:00:00Z");
        setCreatedAt(insideRange, "2026-12-01T10:00:00Z");
        setCreatedAt(atEndBoundary, "2026-12-01T11:00:00Z");

        Instant from = Instant.parse("2026-12-01T10:00:00Z");
        Instant to = Instant.parse("2026-12-01T11:00:00Z");

        PaymentPageResponse response =
                paymentQueryService.listPayments(
                        merchantId,
                        null,
                        from,
                        to,
                        PageRequest.of(0, 20)
                );

        assertThat(response.payments()).hasSize(1);

        assertThat(response.payments().get(0).paymentId())
                .isEqualTo(insideRange.getId());
    }

    @Test
    void shouldNotReturnPaymentsBelongingToAnotherMerchant() {

        UUID merchantA = createMerchant();
        UUID merchantB = createMerchant();

        Payment paymentA = createPayment(merchantA);

        createPayment(merchantB);

        PaymentPageResponse response =
                paymentQueryService.listPayments(
                        merchantA,
                        null,
                        null,
                        null,
                        PageRequest.of(0, 20)
                );

        assertThat(response.payments()).hasSize(1);

        assertThat(response.payments().get(0).paymentId())
                .isEqualTo(paymentA.getId());

        assertThat(response.totalElements()).isEqualTo(1);
    }

    // Helper methods

    private UUID createMerchant() {

        UUID merchantId = UUID.randomUUID();

        jdbcTemplate.update("""
                INSERT INTO merchant.merchants (
                    id,
                    name,
                    email,
                    status,
                    fee_bps,
                    settlement_cutoff
                )
                VALUES (?, ?, ?, 'ACTIVE', 200, '18:00:00')
                """,
                merchantId,
                "Query Test Merchant",
                "query-" + merchantId + "@example.com"
        );

        merchantIds.add(merchantId);

        return merchantId;
    }

    private Payment createPayment(UUID merchantId) {

        Payment payment = new Payment(
                merchantId,
                50000L,
                "INR",
                "ORDER-" + UUID.randomUUID()
        );

        return paymentRepository.saveAndFlush(payment);
    }

    private void setCreatedAt(Payment payment, String createdAt) {

        jdbcTemplate.update("""
                UPDATE payment.payments
                SET created_at = ?
                WHERE id = ?
                """,
                Timestamp.from(Instant.parse(createdAt)),
                payment.getId()
        );
    }

    private void insertEvent(
            UUID paymentId,
            String fromStatus,
            String toStatus,
            String reason,
            String actor,
            String createdAt
    ) {

        jdbcTemplate.update("""
                INSERT INTO payment.payment_events (
                    payment_id,
                    from_status,
                    to_status,
                    reason,
                    actor,
                    created_at
                )
                VALUES (?, ?, ?, ?, ?, ?)
                """,
                paymentId,
                fromStatus,
                toStatus,
                reason,
                actor,
                Timestamp.from(Instant.parse(createdAt))
        );
    }
}
