package com.ledgerflow.core.payment;

import com.fasterxml.jackson.databind.JsonNode;

public record IdempotencyResult(
        IdempotencyOutcome outcome,
        Integer responseCode,
        JsonNode responseBody
) {
}