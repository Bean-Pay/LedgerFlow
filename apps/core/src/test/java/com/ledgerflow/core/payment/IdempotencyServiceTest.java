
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

@DataJpaTest
@AutoConfigureTestDatabase(
        replace = AutoConfigureTestDatabase.Replace.NONE
)
@Import({
        IdempotencyService.class,
        IdempotencyClaimService.class,
        RequestHasher.class,
        IdempotencyServiceTest.TestConfig.class
})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class IdempotencyServiceTest {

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
                "test-" + merchantId + "@example.com"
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
    void shouldReturnNewForFirstRequest() {
        UUID merchantId = createMerchant();

        IdempotencyResult result = idempotencyService.checkRequest(
                merchantId, "key-1", 50000, "INR", "order-1"
        );

        assertThat(result.outcome()).isEqualTo(IdempotencyOutcome.NEW);
        assertThat(result.responseCode()).isNull();
        assertThat(result.responseBody()).isNull();
    }

    @Test
    void shouldReturnInProgressForDuplicateUnfinishedRequest() {
        UUID merchantId = createMerchant();

        idempotencyService.checkRequest(
                merchantId, "key-2", 50000, "INR", "order-2"
        );

        IdempotencyResult result = idempotencyService.checkRequest(
                merchantId, "key-2", 50000, "INR", "order-2"
        );

        assertThat(result.outcome()).isEqualTo(IdempotencyOutcome.IN_PROGRESS);
    }

    @Test
    void shouldReturnKeyReusedForDifferentRequest() {
        UUID merchantId = createMerchant();

        idempotencyService.checkRequest(
                merchantId, "key-3", 50000, "INR", "order-3"
        );

        IdempotencyResult result = idempotencyService.checkRequest(
                merchantId, "key-3", 75000, "INR", "order-3"
        );

        assertThat(result.outcome()).isEqualTo(IdempotencyOutcome.KEY_REUSED);
    }


    @Test
    void shouldReplayCompletedResponse() throws Exception {
        UUID merchantId = createMerchant();

        String key = "key-4";

        idempotencyService.checkRequest(
                merchantId, key, 50000, "INR", "order-4"
        );

        UUID paymentId = UUID.fromString(
                "123e4567-e89b-12d3-a456-426614174000"
        );

        // Create the payment first because payment_id has a foreign key.
        jdbcTemplate.update("""
            INSERT INTO payment.payments (
                id, merchant_id, amount_minor, currency, status, order_ref
            )
            VALUES (?, ?, ?, ?, ?, ?)
            """,
                paymentId,
                merchantId,
                50000L,
                "INR",
                "CREATED",
                "order-4"
        );

        JsonNode responseBody = objectMapper.readTree("""
            {
                "paymentId": "123e4567-e89b-12d3-a456-426614174000",
                "status": "CREATED"
            }
            """);

        idempotencyService.completeRequest(
                merchantId, key, 201, responseBody, paymentId
        );

        IdempotencyResult result = idempotencyService.checkRequest(
                merchantId, key, 50000, "INR", "order-4"
        );

        assertThat(result.outcome()).isEqualTo(IdempotencyOutcome.REPLAY);
        assertThat(result.responseCode()).isEqualTo(201);
        assertThat(result.responseBody()).isEqualTo(responseBody);
    }

}
