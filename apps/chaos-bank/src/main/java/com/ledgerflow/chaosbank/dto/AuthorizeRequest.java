
package com.ledgerflow.chaosbank.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Request to authorize a payment")
public record AuthorizeRequest(

        @Schema(description = "Unique idempotency key",
                example = "idem_pay_001",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String idempotencyKey,

        @Schema(description = "Merchant identifier",
                example = "550e8400-e29b-41d4-a716-446655440000",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String merchantId,

        @Schema(description = "Payment amount in minor currency units",
                example = "50000",
                requiredMode = Schema.RequiredMode.REQUIRED)
        long amountMinor,

        @Schema(description = "Three-letter currency code",
                example = "INR",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String currency
) {}
