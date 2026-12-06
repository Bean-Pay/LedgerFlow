package com.ledgerflow.chaosbank.service;

import com.ledgerflow.chaosbank.dto.ChaosConfig;
import com.ledgerflow.chaosbank.dto.ChaosMode;
import org.springframework.stereotype.Service;

import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicReference;

@Service
public class ChaosConfigService {

    private final AtomicReference<ChaosConfig> currentConfig =
            new AtomicReference<>(ChaosConfig.defaultConfig());

    public ChaosConfig getConfig() {
        return currentConfig.get();
    }

    public ChaosConfig updateConfig(ChaosConfig newConfig) {
        if (newConfig.probability() < 0.0 || newConfig.probability() > 1.0) {
            throw new IllegalArgumentException("Probability must be between 0.0 and 1.0");
        }
        long delay = newConfig.delayMs() > 0 ? newConfig.delayMs() : 5000L;
        ChaosConfig sanitized = new ChaosConfig(
                newConfig.mode() != null ? newConfig.mode() : ChaosMode.NORMAL,
                newConfig.probability(),
                delay
        );
        currentConfig.set(sanitized);
        return sanitized;
    }

    /**
     * Rolls a random number [0.0, 1.0). Triggers configured chaos mode if below probability.
     */
    public ChaosMode rollEffectiveMode() {
        ChaosConfig config = currentConfig.get();
        if (config.mode() == ChaosMode.NORMAL || config.probability() <= 0.0) {
            return ChaosMode.NORMAL;
        }
        return ThreadLocalRandom.current().nextDouble() < config.probability()
                ? config.mode()
                : ChaosMode.NORMAL;
    }
}