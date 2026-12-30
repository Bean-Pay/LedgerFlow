
package com.ledgerflow.core.payment;

import com.ledgerflow.core.merchant.Merchant;
import com.ledgerflow.core.merchant.MerchantRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.jdbc.core.JdbcTemplate;

import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.Future;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(
        replace = AutoConfigureTestDatabase.Replace.NONE
)
class IdempotencyRepositoryTest {

    @Autowired
    private IdempotencyRepository idempotencyRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlatformTransactionManager transactionManager;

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

        return merchantId;
    }

    @Test
    void shouldClaimNewKey() {
        UUID merchantId = createMerchant();

        int result = idempotencyRepository.claimKey(
                merchantId,
                "order-123",
                "hash-123",
                Instant.now().plusSeconds(86400)
        );

        assertThat(result).isEqualTo(1);
    }

    @Test
    void shouldNotClaimDuplicateActiveKey() {
        UUID merchantId = createMerchant();

        Instant expiry = Instant.now().plusSeconds(86400);

        int first = idempotencyRepository.claimKey(
                merchantId, "order-123", "hash-123", expiry
        );

        int second = idempotencyRepository.claimKey(
                merchantId, "order-123", "hash-123", expiry
        );

        assertThat(first).isEqualTo(1);
        assertThat(second).isZero();
    }

    @Test
    void shouldAllowDifferentMerchantsToUseSameKey() {
        UUID merchantA = createMerchant();
        UUID merchantB = createMerchant();

        Instant expiry = Instant.now().plusSeconds(86400);

        int first = idempotencyRepository.claimKey(
                merchantA, "order-123", "hash-123", expiry
        );

        int second = idempotencyRepository.claimKey(
                merchantB, "order-123", "hash-123", expiry
        );

        assertThat(first).isEqualTo(1);
        assertThat(second).isEqualTo(1);
    }

    @Test
    void shouldReclaimExpiredDoneKey() {
        UUID merchantId = createMerchant();

        Instant expired = Instant.now().minusSeconds(60);

        jdbcTemplate.update("""
                INSERT INTO payment.idempotency_keys (
                    merchant_id, idem_key, request_hash, status,
                    response_code, response_body, expires_at
                )
                VALUES (?, ?, ?, 'DONE', 201, '{"result":"success"}'::jsonb, ?)
                """,
                merchantId, "order-123", "old-hash",
                java.sql.Timestamp.from(expired)
        );

        int result = idempotencyRepository.claimKey(
                merchantId,
                "order-123",
                "new-hash",
                Instant.now().plusSeconds(86400)
        );

        assertThat(result).isEqualTo(1);

        IdempotencyKey reclaimed = idempotencyRepository
                .findByMerchantIdAndIdemKey(merchantId, "order-123")
                .orElseThrow();

        assertThat(reclaimed.getStatus()).isEqualTo(IdempotencyStatus.IN_PROGRESS);
        assertThat(reclaimed.getRequestHash()).isEqualTo("new-hash");
        assertThat(reclaimed.getResponseCode()).isNull();
        assertThat(reclaimed.getResponseBody()).isNull();
    }

    @Test
    void shouldNotReclaimExpiredInProgressKey() {
        UUID merchantId = createMerchant();

        Instant expired = Instant.now().minusSeconds(60);

        int first = idempotencyRepository.claimKey(
                merchantId, "order-123", "old-hash",
                expired
        );

        int second = idempotencyRepository.claimKey(
                merchantId,
                "order-123",
                "new-hash",
                Instant.now().plusSeconds(86400)
        );

        assertThat(first).isEqualTo(1);
        assertThat(second).isZero();

        IdempotencyKey existing = idempotencyRepository
                .findByMerchantIdAndIdemKey(merchantId, "order-123")
                .orElseThrow();

        assertThat(existing.getRequestHash()).isEqualTo("old-hash");
        assertThat(existing.getStatus()).isEqualTo(IdempotencyStatus.IN_PROGRESS);
    }


    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void shouldAllowOnlyOneConcurrentRequestToClaimSameKey() throws Exception {

        UUID merchantId = createMerchant();
        Instant expiry = Instant.now().plusSeconds(86400);

        CountDownLatch startSignal = new CountDownLatch(1);

        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<Integer> firstRequest = executor.submit(() -> {
                startSignal.await();

                return new TransactionTemplate(transactionManager)
                        .execute(status -> idempotencyRepository.claimKey(
                                merchantId,
                                "concurrent-order",
                                "hash-123",
                                expiry
                        ));
            });

            Future<Integer> secondRequest = executor.submit(() -> {
                startSignal.await();

                return new TransactionTemplate(transactionManager)
                        .execute(status -> idempotencyRepository.claimKey(
                                merchantId,
                                "concurrent-order",
                                "hash-123",
                                expiry
                        ));
            });

            startSignal.countDown();

            Integer firstResult = firstRequest.get(15, TimeUnit.SECONDS);
            Integer secondResult = secondRequest.get(15, TimeUnit.SECONDS);

            assertThat(List.of(firstResult, secondResult))
                    .containsExactlyInAnyOrder(0, 1);

            Integer recordCount = jdbcTemplate.queryForObject(
                    """
                    SELECT COUNT(*)
                    FROM payment.idempotency_keys
                    WHERE merchant_id = ?
                      AND idem_key = ?
                    """,
                    Integer.class,
                    merchantId,
                    "concurrent-order"
            );

            assertThat(recordCount).isEqualTo(1);

        } finally {
            executor.shutdownNow();
        }
    }


}
