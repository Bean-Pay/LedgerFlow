package com.ledgerflow.core.payment;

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
        PaymentPreparationService.class,
        IdempotencyService.class,
        IdempotencyClaimService.class,
        RequestHasher.class,
        PaymentStateMachine.class,
        PaymentTransitionService.class,
        PaymentPreparationServiceTest.TestConfig.class
})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class PaymentPreparationServiceTest {

    @Autowired
    private PaymentPreparationService preparationService;

    @Autowired
    private IdempotencyService idempotencyService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @TestConfiguration
    static class TestConfig {
        @Bean
        ObjectMapper objectMapper() {
            return new ObjectMapper();
        }
    }

    private UUID testMerchantId;

    private UUID createMerchant() {
        UUID merchantId = UUID.randomUUID();

        jdbcTemplate.update("""
                INSERT INTO merchant.merchants (
                    id, name, email, status, fee_bps, settlement_cutoff
                )
                VALUES (?, ?, ?, 'ACTIVE', 200, '18:00:00')
                """,
                merchantId,
                "Test Merchant",
                "preparation-" + merchantId + "@example.com"
        );

        testMerchantId = merchantId;
        return merchantId;
    }

    @AfterEach
    void cleanUp() {
        if (testMerchantId != null) {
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
    void shouldCreatePaymentAndLinkItToIdempotencyKey() {
        UUID merchantId = createMerchant();
        String idemKey = "prepare-key-1";

        IdempotencyResult claim = idempotencyService.checkRequest(
                merchantId, idemKey, 50000, "INR", "order-1"
        );

        assertThat(claim.outcome()).isEqualTo(IdempotencyOutcome.NEW);

        Payment payment = preparationService.preparePayment(
                merchantId,
                idemKey,
                50000,
                "INR",
                "order-1"
        );

        UUID linkedPaymentId = jdbcTemplate.queryForObject("""
                SELECT payment_id
                FROM payment.idempotency_keys
                WHERE merchant_id = ? AND idem_key = ?
                """,
                UUID.class,
                merchantId,
                idemKey
        );

        String idempotencyStatus = jdbcTemplate.queryForObject("""
                SELECT status
                FROM payment.idempotency_keys
                WHERE merchant_id = ? AND idem_key = ?
                """,
                String.class,
                merchantId,
                idemKey
        );

        assertThat(payment.getId()).isNotNull();
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.CREATED);
        assertThat(linkedPaymentId).isEqualTo(payment.getId());
        assertThat(idempotencyStatus).isEqualTo("IN_PROGRESS");
    }

    @Test
    void shouldRollbackPaymentIfIdempotencyKeyDoesNotExist() {
        UUID merchantId = createMerchant();

        assertThatThrownBy(() ->
                preparationService.preparePayment(
                        merchantId,
                        "missing-key",
                        50000,
                        "INR",
                        "order-2"
                )
        ).isInstanceOf(IllegalStateException.class);

        Integer paymentCount = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM payment.payments
                WHERE merchant_id = ?
                """,
                Integer.class,
                merchantId
        );

        assertThat(paymentCount).isZero();
    }
}