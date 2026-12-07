package com.ledgerflow.core.risk.rules;

import com.ledgerflow.core.risk.*;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
public class NewMerchantHighValueRule implements RiskRule {

    private static final long NEW_MERCHANT_MAX_DAYS = 7L;
    private static final long HIGH_VALUE_MINOR = 500_000L; // Rs. 5,000.00
    private static final int POINTS = 40;

    private final MerchantRiskStatsProvider statsProvider;

    public NewMerchantHighValueRule(MerchantRiskStatsProvider statsProvider) {
        this.statsProvider = statsProvider;
    }

    @Override
    public Optional<RiskSignal> evaluate(RiskContext context) {
        MerchantRiskStats stats = statsProvider.getStats(context.merchantId(), context.timestamp());

        if (stats.merchantAgeDays() < NEW_MERCHANT_MAX_DAYS && context.amountMinor() >= HIGH_VALUE_MINOR) {
            return Optional.of(new RiskSignal(
                    "NEW_MERCHANT_HIGH_VALUE",
                    POINTS,
                    "Merchant age " + stats.merchantAgeDays() + " days with high amount (" + context.amountMinor() + ")"
            ));
        }
        return Optional.empty();
    }
}