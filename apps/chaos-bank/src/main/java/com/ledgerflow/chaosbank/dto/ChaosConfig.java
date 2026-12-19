
package com.ledgerflow.chaosbank.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Configuration for simulated bank failure modes")
public record ChaosConfig(

        @Schema(description = "Simulated bank behavior",
                example = "NORMAL",
                requiredMode = Schema.RequiredMode.REQUIRED)
        ChaosMode mode,

        @Schema(description = "Probability of triggering the configured failure mode",
                example = "0.2",
                minimum = "0.0",
                maximum = "1.0",
                requiredMode = Schema.RequiredMode.REQUIRED)
        double probability,

        @Schema(description = "Delay in milliseconds for SLOW or TIMEOUT modes",
                example = "5000")
        long delayMs
) {
    public static ChaosConfig defaultConfig() {
        return new ChaosConfig(ChaosMode.NORMAL, 0.0, 5000L);
    }
}
