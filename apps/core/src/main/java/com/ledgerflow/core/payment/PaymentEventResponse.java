package com.ledgerflow.core.payment;

import java.time.Instant;

public record PaymentEventResponse(
        PaymentStatus fromStatus,
        PaymentStatus toStatus,
        String reason,
        String actor,
        Instant createdAt
) {
}