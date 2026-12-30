package com.ledgerflow.core.payment;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
public class IdempotencyClaimService {

    private final IdempotencyRepository idempotencyRepository;

    public IdempotencyClaimService(
            IdempotencyRepository idempotencyRepository
    ) {
        this.idempotencyRepository = idempotencyRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public IdempotencyClaimResult claim(
            UUID merchantId,
            String idemKey,
            String requestHash,
            Instant expiresAt
    ) {
        int inserted = idempotencyRepository.claimKey(
                merchantId,
                idemKey,
                requestHash,
                expiresAt
        );

        return inserted == 1
                ? IdempotencyClaimResult.CLAIMED
                : IdempotencyClaimResult.ALREADY_EXISTS;
    }
}