package com.ledgerflow.core.payment;

public enum PaymentStatus {

    CREATED,
    RISK_REVIEW,
    RISK_BLOCKED,
    AUTHORIZED,
    CAPTURED,
    FAILED,
    UNKNOWN,
    REJECTED,
    VOIDED,
    PARTIALLY_REFUNDED,
    REFUNDED
}