package com.ledgerflow.core.risk;

import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.UUID;

@Component
public class DefaultMerchantRiskStatsProvider implements MerchantRiskStatsProvider {

    @Override
    public MerchantRiskStats getStats(UUID merchantId, Instant at) {
        return MerchantRiskStats.empty();
    }
}