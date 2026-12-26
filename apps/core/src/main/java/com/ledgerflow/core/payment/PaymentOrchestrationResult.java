package com.ledgerflow.core.payment;

import com.fasterxml.jackson.databind.JsonNode;

public record PaymentOrchestrationResult(
        int responseCode,
        JsonNode responseBody
) {
}