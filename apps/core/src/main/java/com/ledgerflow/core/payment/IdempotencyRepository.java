
package com.ledgerflow.core.payment;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface IdempotencyRepository
        extends JpaRepository<IdempotencyKey, UUID> {

    @Modifying
    @Query(value = """
            INSERT INTO payment.idempotency_keys (
                merchant_id, idem_key, request_hash, status, expires_at
            )
            VALUES (
                :merchantId, :idemKey, :requestHash, 'IN_PROGRESS', :expiresAt
            )
            ON CONFLICT (merchant_id, idem_key)
            DO UPDATE SET
                request_hash = EXCLUDED.request_hash,
                status = 'IN_PROGRESS',
                response_code = NULL,
                response_body = NULL,
                payment_id = NULL,
                expires_at = EXCLUDED.expires_at
            WHERE
                payment.idempotency_keys.status = 'DONE'
                AND payment.idempotency_keys.expires_at <= CURRENT_TIMESTAMP
            """, nativeQuery = true)
    int claimKey(
            @Param("merchantId") UUID merchantId,
            @Param("idemKey") String idemKey,
            @Param("requestHash") String requestHash,
            @Param("expiresAt") Instant expiresAt
    );

    Optional<IdempotencyKey> findByMerchantIdAndIdemKey(
            UUID merchantId,
            String idemKey
    );
}
