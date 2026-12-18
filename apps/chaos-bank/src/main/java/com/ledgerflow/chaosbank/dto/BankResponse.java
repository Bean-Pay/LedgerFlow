
package com.ledgerflow.chaosbank.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

@Schema(description = "Response returned by the simulated bank")
public record BankResponse(

        @Schema(description = "Unique bank transaction reference",
                example = "bnk_a1b2c3d4e5f6",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String bankRef,

        @Schema(description = "Current transaction status",
                example = "APPROVED",
                allowableValues = {"APPROVED", "CAPTURED", "DECLINED"},
                requiredMode = Schema.RequiredMode.REQUIRED)
        String status,

        @Schema(description = "Payment amount in minor currency units",
                example = "50000",
                requiredMode = Schema.RequiredMode.REQUIRED)
        long amountMinor,

        @Schema(description = "Three-letter currency code",
                example = "INR",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String currency,

        @Schema(description = "Time when this response was generated",
                example = "2026-12-19T10:30:00Z",
                type = "string",
                format = "date-time",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Instant timestamp
) {}
