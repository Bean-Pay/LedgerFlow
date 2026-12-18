
package com.ledgerflow.chaosbank;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import org.springframework.context.annotation.Configuration;

@Configuration
@OpenAPIDefinition(
        info = @Info(
                title = "Chaos Bank API",
                version = "1.0.0",
                description = "Simulated external bank service with configurable failure modes for LedgerFlow."
        )
)
public class OpenApiConfig {
}
