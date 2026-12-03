package com.ledgerflow.core.risk;

import java.util.List;

public record RiskAssessmentResult(
        int score,
        RiskDecision decision,
        List<RiskSignal> signals
) {}