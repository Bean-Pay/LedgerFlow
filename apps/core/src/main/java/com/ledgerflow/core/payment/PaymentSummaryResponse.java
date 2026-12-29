package com.ledgerflow.core.payment;

import java.time.Instant;
import java.util.UUID;

public record PaymentSummaryResponse(
        UUID paymentId,
        long amountMinor,
        String currency,
        PaymentStatus status,
        String orderRef,
        String bankRef,
        String failureCode,
        Instant createdAt,
        Instant updatedAt
) {
}