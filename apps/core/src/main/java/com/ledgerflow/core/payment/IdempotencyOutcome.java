package com.ledgerflow.core.payment;

public enum IdempotencyOutcome {
    NEW,
    REPLAY,
    KEY_REUSED,
    IN_PROGRESS
}