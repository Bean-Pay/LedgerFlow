package com.ledgerflow.core.risk;

import com.ledgerflow.core.risk.rules.AmountSpikeRule;
import com.ledgerflow.core.risk.rules.NewMerchantHighValueRule;
import com.ledgerflow.core.risk.rules.VelocityRule;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class RiskRulesV1Test {

    private RiskContext sampleContext(long amountMinor) {
        return new RiskContext(UUID.randomUUID(), UUID.randomUUID(), amountMinor, "INR", Instant.now());
    }

    @Test
    void velocityRule_triggersWhenRecentCountMeetsThreshold() {
        MerchantRiskStatsProvider stub = (id, at) -> new MerchantRiskStats(5, 10_000L, 30L);
        VelocityRule rule = new VelocityRule(stub);

        var signal = rule.evaluate(sampleContext(10_000L));

        assertThat(signal).isPresent();
        assertThat(signal.get().ruleCode()).isEqualTo("VELOCITY");
        assertThat(signal.get().points()).isEqualTo(35);
    }

    @Test
    void amountSpikeRule_triggersAtThreeTimesAverage_andIgnoresZeroAverage() {
        MerchantRiskStatsProvider spikeStub = (id, at) -> new MerchantRiskStats(2, 10_000L, 30L);
        AmountSpikeRule rule = new AmountSpikeRule(spikeStub);

        assertThat(rule.evaluate(sampleContext(30_000L)))
                .isPresent()
                .get()
                .extracting(RiskSignal::ruleCode)
                .isEqualTo("AMOUNT_SPIKE");

        MerchantRiskStatsProvider noHistoryStub = (id, at) -> new MerchantRiskStats(0, 0L, 30L);
        assertThat(new AmountSpikeRule(noHistoryStub).evaluate(sampleContext(30_000L))).isEmpty();
    }

    @Test
    void newMerchantHighValueRule_triggersForNewMerchantWithLargeAmount() {
        MerchantRiskStatsProvider newMerchantStub = (id, at) -> new MerchantRiskStats(1, 0L, 2L);
        NewMerchantHighValueRule rule = new NewMerchantHighValueRule(newMerchantStub);

        var signal = rule.evaluate(sampleContext(500_000L));

        assertThat(signal).isPresent();
        assertThat(signal.get().ruleCode()).isEqualTo("NEW_MERCHANT_HIGH_VALUE");
        assertThat(signal.get().points()).isEqualTo(40);
    }
}