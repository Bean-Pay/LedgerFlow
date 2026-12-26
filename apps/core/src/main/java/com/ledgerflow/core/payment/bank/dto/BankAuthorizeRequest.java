package com.ledgerflow.core.payment.bank.dto;

import java.util.UUID;

public record BankAuthorizeRequest(
        String idempotencyKey,
        UUID merchantId,
        long amountMinor,
        String currency
) {
}