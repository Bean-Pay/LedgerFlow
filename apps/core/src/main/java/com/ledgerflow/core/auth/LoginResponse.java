package com.ledgerflow.core.auth;

public record LoginResponse(
        String accessToken,
        String tokenType,
        long expiresIn
) {
}