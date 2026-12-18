package com.ledgerflow.core.apikey;

import jakarta.validation.constraints.NotNull;

public record CreateApiKeyRequest(
        @NotNull ApiKeyMode mode
) {}