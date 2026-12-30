package com.ledgerflow.core.payment.bank.dto;

import java.time.Instant;

public record BankResponse(
        String bankRef,
        BankTransactionStatus status,
        long amountMinor,
        String currency,
        Instant timestamp
) {
}