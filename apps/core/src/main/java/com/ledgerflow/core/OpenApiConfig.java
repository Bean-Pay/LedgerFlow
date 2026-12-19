
package com.ledgerflow.core;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import org.springframework.context.annotation.Configuration;

@Configuration
@OpenAPIDefinition(
        info = @Info(
                title = "LedgerFlow API",
                version = "1.0.0",
                description = "Payment processing and merchant management API for LedgerFlow."
        )
)
public class OpenApiConfig {
}
