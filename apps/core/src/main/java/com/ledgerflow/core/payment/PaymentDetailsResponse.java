package com.ledgerflow.core.payment;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record PaymentDetailsResponse(
        UUID paymentId,
        long amountMinor,
        String currency,
        PaymentStatus status,
        String orderRef,
        String bankRef,
        String failureCode,
        Instant createdAt,
        Instant updatedAt,
        List<PaymentEventResponse> events
) {
}