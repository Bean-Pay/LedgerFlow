package com.ledgerflow.core.payment;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.JsonNode;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Service
public class IdempotencyService {

    private static final Duration KEY_TTL = Duration.ofHours(24);

    private final RequestHasher requestHasher;
    private final IdempotencyRepository idempotencyRepository;
    private final IdempotencyClaimService claimService;

    public IdempotencyService(
            RequestHasher requestHasher,
            IdempotencyRepository idempotencyRepository,
            IdempotencyClaimService claimService
    ) {
        this.requestHasher = requestHasher;
        this.idempotencyRepository = idempotencyRepository;
        this.claimService = claimService;
    }

    @Transactional
    public IdempotencyResult checkRequest(
            UUID merchantId,
            String idemKey,
            long amountMinor,
            String currency,
            String orderRef
    ) {
        String requestHash = requestHasher.hash(
                amountMinor,
                currency,
                orderRef
        );

        IdempotencyClaimResult claimResult = claimService.claim(
                merchantId,
                idemKey,
                requestHash,
                Instant.now().plus(KEY_TTL)
        );

        if (claimResult == IdempotencyClaimResult.CLAIMED) {
            return new IdempotencyResult(
                    IdempotencyOutcome.NEW,
                    null,
                    null
            );
        }

        IdempotencyKey existing = idempotencyRepository
                .findByMerchantIdAndIdemKey(merchantId, idemKey)
                .orElseThrow(() -> new IllegalStateException(
                        "Idempotency key disappeared after conflict"
                ));

        if (!existing.getRequestHash().equals(requestHash)) {
            return new IdempotencyResult(
                    IdempotencyOutcome.KEY_REUSED,
                    null,
                    null
            );
        }

        if (existing.getStatus() == IdempotencyStatus.IN_PROGRESS) {
            return new IdempotencyResult(
                    IdempotencyOutcome.IN_PROGRESS,
                    null,
                    null
            );
        }

        return new IdempotencyResult(
                IdempotencyOutcome.REPLAY,
                existing.getResponseCode(),
                existing.getResponseBody()
        );
    }

    @Transactional
    public void completeRequest(
            UUID merchantId,
            String idemKey,
            int responseCode,
            JsonNode responseBody,
            UUID paymentId
    ) {
        IdempotencyKey key = idempotencyRepository
                .findByMerchantIdAndIdemKey(merchantId, idemKey)
                .orElseThrow(() -> new IllegalStateException(
                        "Idempotency key not found"
                ));

        key.markDone(responseCode, responseBody, paymentId);
    }

    @Transactional
    public void linkPayment(
            UUID merchantId,
            String idemKey,
            UUID paymentId
    ) {
        IdempotencyKey key = idempotencyRepository
                .findByMerchantIdAndIdemKey(merchantId, idemKey)
                .orElseThrow(() -> new IllegalStateException(
                        "Idempotency key not found"
                ));

        key.linkPayment(paymentId);
    }

}