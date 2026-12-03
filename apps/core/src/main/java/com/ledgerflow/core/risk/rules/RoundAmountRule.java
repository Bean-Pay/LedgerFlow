package com.ledgerflow.core.risk.rules;

import com.ledgerflow.core.risk.RiskContext;
import com.ledgerflow.core.risk.RiskRule;
import com.ledgerflow.core.risk.RiskSignal;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
public class RoundAmountRule implements RiskRule {

    private static final long MIN_ROUND_AMOUNT_MINOR = 100_000L; // Rs. 1,000.00
    private static final long ROUND_MULTIPLE_MINOR = 10_000L;    // Multiple of Rs. 100.00
    private static final int POINTS = 15;

    @Override
    public Optional<RiskSignal> evaluate(RiskContext context) {
        long amount = context.amountMinor();
        if (amount >= MIN_ROUND_AMOUNT_MINOR && amount % ROUND_MULTIPLE_MINOR == 0) {
            return Optional.of(new RiskSignal(
                    "ROUND_AMOUNT",
                    POINTS,
                    "Payment is a large round amount (" + amount + " minor units)"
            ));
        }
        return Optional.empty();
    }
}