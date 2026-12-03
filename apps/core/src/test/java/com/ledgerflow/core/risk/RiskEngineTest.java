package com.ledgerflow.core.risk;

import com.ledgerflow.core.risk.rules.RoundAmountRule;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class RiskEngineTest {

    @Test
    void roundAmountRule_triggersOnLargeRoundAmount() {
        RoundAmountRule rule = new RoundAmountRule();
        RiskContext ctx = new RiskContext(
                UUID.randomUUID(), UUID.randomUUID(), 500_000L, "INR", Instant.now()
        );

        var signal = rule.evaluate(ctx);

        assertThat(signal).isPresent();
        assertThat(signal.get().ruleCode()).isEqualTo("ROUND_AMOUNT");
        assertThat(signal.get().points()).isEqualTo(15);
    }

    @Test
    void roundAmountRule_ignoresNonRoundAmount() {
        RoundAmountRule rule = new RoundAmountRule();
        RiskContext ctx = new RiskContext(
                UUID.randomUUID(), UUID.randomUUID(), 49_950L, "INR", Instant.now()
        );

        assertThat(rule.evaluate(ctx)).isEmpty();
    }

    @Test
    void engine_mapsScoreToAllowReviewAndBlock() {
        RiskRule rule20 = ctx -> java.util.Optional.of(new RiskSignal("R1", 20, "20 pts"));
        RiskRule rule35 = ctx -> java.util.Optional.of(new RiskSignal("R2", 35, "35 pts"));
        RiskRule rule50 = ctx -> java.util.Optional.of(new RiskSignal("R3", 50, "50 pts"));

        RiskContext ctx = new RiskContext(
                UUID.randomUUID(), UUID.randomUUID(), 100_000L, "INR", Instant.now()
        );

        RiskEngine allowEngine = new RiskEngine(List.of(rule20), 30, 70);
        assertThat(allowEngine.assess(ctx).decision()).isEqualTo(RiskDecision.ALLOW);

        RiskEngine reviewEngine = new RiskEngine(List.of(rule35), 30, 70);
        assertThat(reviewEngine.assess(ctx).decision()).isEqualTo(RiskDecision.REVIEW);

        RiskEngine blockEngine = new RiskEngine(List.of(rule35, rule50), 30, 70);
        RiskAssessmentResult result = blockEngine.assess(ctx);
        assertThat(result.decision()).isEqualTo(RiskDecision.BLOCK);
        assertThat(result.score()).isEqualTo(85);
    }
}