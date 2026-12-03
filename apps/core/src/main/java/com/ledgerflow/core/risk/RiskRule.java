package com.ledgerflow.core.risk;

import java.util.Optional;

public interface RiskRule {
    Optional<RiskSignal> evaluate(RiskContext context);
}