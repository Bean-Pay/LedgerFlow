package com.ledgerflow.core.risk.rules;

import com.ledgerflow.core.risk.*;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
public class VelocityRule implements RiskRule {

    private static final int MAX_RECENT_PAYMENTS = 5;
    private static final int POINTS = 35;

    private final MerchantRiskStatsProvider statsProvider;

    public VelocityRule(MerchantRiskStatsProvider statsProvider) {
        this.statsProvider = statsProvider;
    }

    @Override
    public Optional<RiskSignal> evaluate(RiskContext context) {
        MerchantRiskStats stats = statsProvider.getStats(context.merchantId(), context.timestamp());
        if (stats.recentPaymentCount() >= MAX_RECENT_PAYMENTS) {
            return Optional.of(new RiskSignal(
                    "VELOCITY",
                    POINTS,
                    "High payment velocity: " + stats.recentPaymentCount() + " recent payments"
            ));
        }
        return Optional.empty();
    }
}