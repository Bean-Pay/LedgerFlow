package com.ledgerflow.core.risk.rules;

import com.ledgerflow.core.risk.*;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
public class AmountSpikeRule implements RiskRule {

    private static final int SPIKE_MULTIPLIER = 3;
    private static final int POINTS = 30;

    private final MerchantRiskStatsProvider statsProvider;

    public AmountSpikeRule(MerchantRiskStatsProvider statsProvider) {
        this.statsProvider = statsProvider;
    }

    @Override
    public Optional<RiskSignal> evaluate(RiskContext context) {
        MerchantRiskStats stats = statsProvider.getStats(context.merchantId(), context.timestamp());
        long avg = stats.averageAmountMinor();

        if (avg > 0 && context.amountMinor() >= avg * SPIKE_MULTIPLIER) {
            return Optional.of(new RiskSignal(
                    "AMOUNT_SPIKE",
                    POINTS,
                    "Amount " + context.amountMinor() + " is >= " + SPIKE_MULTIPLIER + "x merchant average (" + avg + ")"
            ));
        }
        return Optional.empty();
    }
}