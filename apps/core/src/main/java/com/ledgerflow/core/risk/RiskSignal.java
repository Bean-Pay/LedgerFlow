package com.ledgerflow.core.risk;

public record RiskSignal(
        String ruleCode,
        int points,
        String detail
) {}