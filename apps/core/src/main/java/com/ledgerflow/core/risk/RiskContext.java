package com.ledgerflow.core.risk;

import java.time.Instant;
import java.util.UUID;

public record RiskContext(
        UUID paymentId,
        UUID merchantId,
        long amountMinor,
        String currency,
        Instant timestamp
) {}