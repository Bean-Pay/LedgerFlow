package com.ledgerflow.core.risk;

public record MerchantRiskStats(
        int recentPaymentCount,
        long averageAmountMinor,
        long merchantAgeDays
) {
    public static MerchantRiskStats empty() {
        return new MerchantRiskStats(0, 0L, 30L);
    }
}