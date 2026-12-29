package com.ledgerflow.core.payment;

import org.springframework.stereotype.Component;

import java.util.Objects;
import java.util.Set;

@Component
public class PaymentStateMachine {

    public boolean canTransition(PaymentStatus from, PaymentStatus to) {

        Objects.requireNonNull(from, "Current status cannot be null");
        Objects.requireNonNull(to, "Target status cannot be null");

        return switch (from) {

            case CREATED -> Set.of(
                    PaymentStatus.RISK_REVIEW,
                    PaymentStatus.RISK_BLOCKED,
                    PaymentStatus.AUTHORIZED,
                    PaymentStatus.FAILED,
                    PaymentStatus.UNKNOWN
            ).contains(to);

            case RISK_REVIEW -> Set.of(
                    PaymentStatus.CREATED,
                    PaymentStatus.REJECTED
            ).contains(to);

            case AUTHORIZED -> Set.of(
                    PaymentStatus.CAPTURED,
                    PaymentStatus.UNKNOWN,
                    PaymentStatus.VOIDED
            ).contains(to);

            case UNKNOWN -> Set.of(
                    PaymentStatus.AUTHORIZED,
                    PaymentStatus.CAPTURED,
                    PaymentStatus.FAILED
            ).contains(to);

            case CAPTURED -> Set.of(
                    PaymentStatus.PARTIALLY_REFUNDED,
                    PaymentStatus.REFUNDED
            ).contains(to);

            case RISK_BLOCKED, FAILED, REJECTED, VOIDED,
                 PARTIALLY_REFUNDED, REFUNDED -> false;
        };
    }

    public void validateTransition(PaymentStatus from, PaymentStatus to) {

        if (!canTransition(from, to)) {
            throw new IllegalStateException(
                    "Invalid payment status transition: " + from + " -> " + to
            );
        }
    }
}