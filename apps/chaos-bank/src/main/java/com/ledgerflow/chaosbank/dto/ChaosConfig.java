package com.ledgerflow.chaosbank.dto;

public record ChaosConfig(
        ChaosMode mode,
        double probability,
        long delayMs
) {
    public static ChaosConfig defaultConfig() {
        return new ChaosConfig(ChaosMode.NORMAL, 0.0, 5000L);
    }
}