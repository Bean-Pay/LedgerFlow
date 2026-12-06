package com.ledgerflow.core.risk;

import java.time.Instant;
import java.util.UUID;

public interface MerchantRiskStatsProvider {
    MerchantRiskStats getStats(UUID merchantId, Instant at);
}