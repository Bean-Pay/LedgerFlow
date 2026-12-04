package com.ledgerflow.core.risk;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
public class RiskEngine {

    private final List<RiskRule> rules;
    private final int reviewThreshold;
    private final int blockThreshold;

    public RiskEngine(
            List<RiskRule> rules,
            @Value("${risk.thresholds.review:30}") int reviewThreshold,
            @Value("${risk.thresholds.block:70}") int blockThreshold
    ) {
        this.rules = rules;
        this.reviewThreshold = reviewThreshold;
        this.blockThreshold = blockThreshold;
    }

    public RiskAssessmentResult assess(RiskContext context) {
        List<RiskSignal> signals = rules.stream()
                .map(rule -> rule.evaluate(context))
                .flatMap(Optional::stream)
                .toList();

        int rawScore = signals.stream()
                .mapToInt(RiskSignal::points)
                .sum();

        int boundedScore = Math.min(100, Math.max(0, rawScore));
        RiskDecision decision = mapDecision(boundedScore);

        return new RiskAssessmentResult(boundedScore, decision, signals);
    }

    private RiskDecision mapDecision(int score) {
        if (score >= blockThreshold) {
            return RiskDecision.BLOCK;
        }
        if (score >= reviewThreshold) {
            return RiskDecision.REVIEW;
        }
        return RiskDecision.ALLOW;
    }
}