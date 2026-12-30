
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
        PaymentFinalizationService.class,
        PaymentTransitionService.class,
        PaymentStateMachine.class,
        IdempotencyService.class,
        IdempotencyClaimService.class,
        RequestHasher.class,
        PaymentFinalizationServiceTest.TestConfig.class
})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class PaymentFinalizationServiceTest {

    @Autowired
    private PaymentFinalizationService finalizationService;

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private PaymentEventRepository paymentEventRepository;

    @Autowired
    private IdempotencyService idempotencyService;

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
                "Finalization Test Merchant",
                "finalization-" + merchantId + "@example.com"
        );

        String idemKey = "finalization-" + UUID.randomUUID();

        IdempotencyResult claim = idempotencyService.checkRequest(
                merchantId,
                idemKey,
                50000,
                "INR",
                "ORDER-FINALIZATION"
        );

        assertThat(claim.outcome()).isEqualTo(IdempotencyOutcome.NEW);

        Payment payment = paymentRepository.saveAndFlush(
                new Payment(
                        merchantId,
                        50000,
                        "INR",
                        "ORDER-FINALIZATION"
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

        jdbcTemplate.execute("""
                DROP TRIGGER IF EXISTS reject_done_idempotency_test
                ON payment.idempotency_keys
                """);

        jdbcTemplate.execute("""
                DROP FUNCTION IF EXISTS
                payment.reject_done_idempotency_test()
                """);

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
    void shouldFinalizePaymentAndCompleteIdempotency() throws Exception {

        TestPayment testPayment = createTestPayment();

        JsonNode responseBody = objectMapper.readTree("""
                {
                    "paymentId": "test-payment",
                    "status": "AUTHORIZED"
                }
                """);

        Payment finalized = finalizationService.finalizePayment(
                testPayment.paymentId(),
                testPayment.merchantId(),
                testPayment.idemKey(),
                PaymentStatus.AUTHORIZED,
                "Bank approved payment",
                "BANK",
                "BANK-REF-001",
                null,
                200,
                responseBody
        );

        assertThat(finalized.getStatus())
                .isEqualTo(PaymentStatus.AUTHORIZED);

        assertThat(finalized.getBankRef())
                .isEqualTo("BANK-REF-001");

        var events = paymentEventRepository
                .findByPaymentIdOrderByCreatedAtAsc(
                        testPayment.paymentId()
                );

        assertThat(events).hasSize(1);
        assertThat(events.get(0).getFromStatus())
                .isEqualTo(PaymentStatus.CREATED);
        assertThat(events.get(0).getToStatus())
                .isEqualTo(PaymentStatus.AUTHORIZED);

        IdempotencyResult replay = idempotencyService.checkRequest(
                testPayment.merchantId(),
                testPayment.idemKey(),
                50000,
                "INR",
                "ORDER-FINALIZATION"
        );

        assertThat(replay.outcome())
                .isEqualTo(IdempotencyOutcome.REPLAY);
        assertThat(replay.responseCode()).isEqualTo(200);
        assertThat(replay.responseBody()).isEqualTo(responseBody);
    }

    @Test
    void shouldRollbackPaymentAndEventWhenIdempotencyCompletionFails()
            throws Exception {

        TestPayment testPayment = createTestPayment();

        jdbcTemplate.execute("""
                CREATE OR REPLACE FUNCTION
                payment.reject_done_idempotency_test()
                RETURNS trigger AS $$
                BEGIN
                    IF NEW.status = 'DONE' THEN
                        RAISE EXCEPTION
                            'Simulated idempotency completion failure';
                    END IF;
                    RETURN NEW;
                END;
                $$ LANGUAGE plpgsql
                """);

        jdbcTemplate.execute("""
                CREATE TRIGGER reject_done_idempotency_test
                BEFORE UPDATE ON payment.idempotency_keys
                FOR EACH ROW
                EXECUTE FUNCTION payment.reject_done_idempotency_test()
                """);

        JsonNode responseBody = objectMapper.readTree("""
                {
                    "paymentId": "test-payment",
                    "status": "AUTHORIZED"
                }
                """);

        assertThatThrownBy(() ->
                finalizationService.finalizePayment(
                        testPayment.paymentId(),
                        testPayment.merchantId(),
                        testPayment.idemKey(),
                        PaymentStatus.AUTHORIZED,
                        "Bank approved payment",
                        "BANK",
                        "BANK-REF-002",
                        null,
                        200,
                        responseBody
                )
        ).isInstanceOf(RuntimeException.class);

        Payment savedPayment = paymentRepository
                .findById(testPayment.paymentId())
                .orElseThrow();

        assertThat(savedPayment.getStatus())
                .isEqualTo(PaymentStatus.CREATED);

        assertThat(savedPayment.getBankRef()).isNull();

        assertThat(paymentEventRepository
                .findByPaymentIdOrderByCreatedAtAsc(
                        testPayment.paymentId()
                ))
                .isEmpty();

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

    @Test
    void shouldRecordAuthorizationProgressAndBankReference() {

        TestPayment testPayment = createTestPayment();

        Payment updated = finalizationService.recordProgress(
                testPayment.paymentId(),
                PaymentStatus.AUTHORIZED,
                "Bank approved payment",
                "BANK",
                "BANK-REF-PROGRESS-001",
                null
        );

        assertThat(updated.getStatus())
                .isEqualTo(PaymentStatus.AUTHORIZED);

        assertThat(updated.getBankRef())
                .isEqualTo("BANK-REF-PROGRESS-001");

        Payment savedPayment = paymentRepository
                .findById(testPayment.paymentId())
                .orElseThrow();

        assertThat(savedPayment.getStatus())
                .isEqualTo(PaymentStatus.AUTHORIZED);

        assertThat(savedPayment.getBankRef())
                .isEqualTo("BANK-REF-PROGRESS-001");

        var events = paymentEventRepository
                .findByPaymentIdOrderByCreatedAtAsc(
                        testPayment.paymentId()
                );

        assertThat(events).hasSize(1);

        assertThat(events.get(0).getFromStatus())
                .isEqualTo(PaymentStatus.CREATED);

        assertThat(events.get(0).getToStatus())
                .isEqualTo(PaymentStatus.AUTHORIZED);
    }

    @Test
    void shouldKeepIdempotencyInProgressAfterRecordingAuthorization() {

        TestPayment testPayment = createTestPayment();

        finalizationService.recordProgress(
                testPayment.paymentId(),
                PaymentStatus.AUTHORIZED,
                "Bank approved payment",
                "BANK",
                "BANK-REF-PROGRESS-002",
                null
        );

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

        IdempotencyResult result = idempotencyService.checkRequest(
                testPayment.merchantId(),
                testPayment.idemKey(),
                50000,
                "INR",
                "ORDER-FINALIZATION"
        );

        assertThat(result.outcome())
                .isEqualTo(IdempotencyOutcome.IN_PROGRESS);
    }
}
