
package com.ledgerflow.core.payment;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@AutoConfigureTestDatabase(
        replace = AutoConfigureTestDatabase.Replace.NONE
)
@Import({
        PaymentAttemptRecoveryService.class,
        PaymentTransitionService.class,
        PaymentStateMachine.class,
        IdempotencyService.class,
        IdempotencyClaimService.class,
        RequestHasher.class,
        PaymentAttemptRecoveryServiceTest.TestConfig.class
})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class PaymentAttemptRecoveryServiceTest {

    @Autowired
    private PaymentAttemptRecoveryService recoveryService;

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private PaymentEventRepository paymentEventRepository;

    @Autowired
    private IdempotencyService idempotencyService;

    @Autowired
    private PaymentTransitionService transitionService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    private UUID testMerchantId;

    @TestConfiguration
    static class TestConfig {

        @Bean
        ObjectMapper objectMapper() {
            return new ObjectMapper();
        }
    }

    private record TestPayment(
            UUID merchantId,
            UUID paymentId,
            String idemKey
    ) {}

    private TestPayment createTestPayment() {

        UUID merchantId = UUID.randomUUID();
        testMerchantId = merchantId;

        jdbcTemplate.update("""
                INSERT INTO merchant.merchants (
                    id, name, email, status, fee_bps, settlement_cutoff
                )
                VALUES (?, ?, ?, 'ACTIVE', 200, '18:00:00')
                """,
                merchantId,
                "Recovery Test Merchant",
                "recovery-" + merchantId + "@example.com"
        );

        String idemKey = "recovery-" + UUID.randomUUID();

        IdempotencyResult claim = idempotencyService.checkRequest(
                merchantId,
                idemKey,
                50000,
                "INR",
                "ORDER-RECOVERY"
        );

        assertThat(claim.outcome()).isEqualTo(IdempotencyOutcome.NEW);

        Payment payment = paymentRepository.saveAndFlush(
                new Payment(
                        merchantId,
                        50000,
                        "INR",
                        "ORDER-RECOVERY"
                )
        );

        idempotencyService.linkPayment(
                merchantId,
                idemKey,
                payment.getId()
        );

        return new TestPayment(
                merchantId,
                payment.getId(),
                idemKey
        );
    }

    @AfterEach
    void cleanUp() {

        if (testMerchantId != null) {

            jdbcTemplate.update("""
                    DELETE FROM payment.payment_events
                    WHERE payment_id IN (
                        SELECT id FROM payment.payments
                        WHERE merchant_id = ?
                    )
                    """, testMerchantId);

            jdbcTemplate.update(
                    "DELETE FROM payment.idempotency_keys WHERE merchant_id = ?",
                    testMerchantId
            );

            jdbcTemplate.update(
                    "DELETE FROM payment.payments WHERE merchant_id = ?",
                    testMerchantId
            );

            jdbcTemplate.update(
                    "DELETE FROM merchant.merchants WHERE id = ?",
                    testMerchantId
            );
        }
    }

    @Test
    void shouldDeleteUnsentAttemptAndAllowSameKeyToBeClaimedAgain() {

        TestPayment testPayment = createTestPayment();

        recoveryService.releaseUnsentAttempt(
                testPayment.merchantId(),
                testPayment.idemKey(),
                testPayment.paymentId()
        );

        assertThat(paymentRepository.findById(testPayment.paymentId()))
                .isEmpty();

        assertThat(idempotencyService.checkRequest(
                testPayment.merchantId(),
                testPayment.idemKey(),
                50000,
                "INR",
                "ORDER-RECOVERY"
        ).outcome()).isEqualTo(IdempotencyOutcome.NEW);
    }

    @Test
    void shouldPreserveCompletedAttempt() throws Exception {

        TestPayment testPayment = createTestPayment();

        transitionService.transition(
                testPayment.paymentId(),
                PaymentStatus.AUTHORIZED,
                "Bank approved payment",
                "BANK"
        );

        JsonNode responseBody = objectMapper.readTree("""
                {
                    "status": "AUTHORIZED"
                }
                """);

        idempotencyService.completeRequest(
                testPayment.merchantId(),
                testPayment.idemKey(),
                200,
                responseBody,
                testPayment.paymentId()
        );

        assertThatThrownBy(() ->
                recoveryService.releaseUnsentAttempt(
                        testPayment.merchantId(),
                        testPayment.idemKey(),
                        testPayment.paymentId()
                )
        ).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("IN_PROGRESS");

        assertThat(paymentRepository.findById(testPayment.paymentId()))
                .isPresent();

        assertThat(paymentRepository.findById(testPayment.paymentId())
                .orElseThrow().getStatus())
                .isEqualTo(PaymentStatus.AUTHORIZED);

        assertThat(paymentEventRepository
                .findByPaymentIdOrderByCreatedAtAsc(
                        testPayment.paymentId()
                ))
                .hasSize(1);
    }

    @Test
    void shouldRejectMismatchedPaymentWithoutDeletingRecords() {

        TestPayment testPayment = createTestPayment();

        UUID differentPaymentId = UUID.randomUUID();

        assertThatThrownBy(() ->
                recoveryService.releaseUnsentAttempt(
                        testPayment.merchantId(),
                        testPayment.idemKey(),
                        differentPaymentId
                )
        ).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("not linked");

        assertThat(paymentRepository.findById(testPayment.paymentId()))
                .isPresent();

        String idempotencyStatus = jdbcTemplate.queryForObject("""
                SELECT status
                FROM payment.idempotency_keys
                WHERE merchant_id = ? AND idem_key = ?
                """,
                String.class,
                testPayment.merchantId(),
                testPayment.idemKey()
        );

        assertThat(idempotencyStatus).isEqualTo("IN_PROGRESS");
    }
}
