package com.ledgerflow.core.apikey;

import java.util.UUID;

public record ApiKeyResponse(
        UUID id,
        String apiKey,
        String mode,
        String status,
        String message
) {}