package com.ledgerflow.core.payment;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class PaymentStateMachineTest {

    private PaymentStateMachine stateMachine;

    @BeforeEach
    void setUp() {
        stateMachine = new PaymentStateMachine();
    }

    @Test
    void shouldAllowAllValidTransitions() {

        assertTrue(stateMachine.canTransition(
                PaymentStatus.CREATED, PaymentStatus.RISK_REVIEW));

        assertTrue(stateMachine.canTransition(
                PaymentStatus.CREATED, PaymentStatus.RISK_BLOCKED));

        assertTrue(stateMachine.canTransition(
                PaymentStatus.CREATED, PaymentStatus.AUTHORIZED));

        assertTrue(stateMachine.canTransition(
                PaymentStatus.CREATED, PaymentStatus.FAILED));

        assertTrue(stateMachine.canTransition(
                PaymentStatus.CREATED, PaymentStatus.UNKNOWN));

        assertTrue(stateMachine.canTransition(
                PaymentStatus.RISK_REVIEW, PaymentStatus.CREATED));

        assertTrue(stateMachine.canTransition(
                PaymentStatus.RISK_REVIEW, PaymentStatus.REJECTED));

        assertTrue(stateMachine.canTransition(
                PaymentStatus.AUTHORIZED, PaymentStatus.CAPTURED));

        assertTrue(stateMachine.canTransition(
                PaymentStatus.AUTHORIZED, PaymentStatus.UNKNOWN));

        assertTrue(stateMachine.canTransition(
                PaymentStatus.AUTHORIZED, PaymentStatus.VOIDED));

        assertTrue(stateMachine.canTransition(
                PaymentStatus.UNKNOWN, PaymentStatus.CAPTURED));

        assertTrue(stateMachine.canTransition(
                PaymentStatus.UNKNOWN, PaymentStatus.FAILED));

        assertTrue(stateMachine.canTransition(
                PaymentStatus.CAPTURED, PaymentStatus.PARTIALLY_REFUNDED));

        assertTrue(stateMachine.canTransition(
                PaymentStatus.CAPTURED, PaymentStatus.REFUNDED));
    }

    @Test
    void shouldRejectTransitionsToSameStatus() {

        for (PaymentStatus status : PaymentStatus.values()) {
            assertFalse(stateMachine.canTransition(status, status));
        }
    }

    @Test
    void shouldRejectTransitionsFromTerminalStatuses() {

        PaymentStatus[] terminalStatuses = {
                PaymentStatus.RISK_BLOCKED,
                PaymentStatus.FAILED,
                PaymentStatus.REJECTED,
                PaymentStatus.VOIDED,
                PaymentStatus.REFUNDED
        };

        for (PaymentStatus status : terminalStatuses) {
            for (PaymentStatus target : PaymentStatus.values()) {
                assertFalse(stateMachine.canTransition(status, target));
            }
        }
    }

    @Test
    void shouldThrowExceptionForInvalidTransition() {

        assertThrows(
                IllegalStateException.class,
                () -> stateMachine.validateTransition(
                        PaymentStatus.CAPTURED,
                        PaymentStatus.CREATED
                )
        );
    }

    @Test
    void shouldThrowExceptionWhenStatusIsNull() {

        assertThrows(
                NullPointerException.class,
                () -> stateMachine.canTransition(
                        null, PaymentStatus.CREATED
                )
        );
    }


    @Test
    void shouldAllowOnlyBlueprintDefinedTransitions() {

        Map<PaymentStatus, Set<PaymentStatus>> allowedTransitions = Map.of(
                PaymentStatus.CREATED, Set.of(
                        PaymentStatus.RISK_REVIEW,
                        PaymentStatus.RISK_BLOCKED,
                        PaymentStatus.AUTHORIZED,
                        PaymentStatus.FAILED,
                        PaymentStatus.UNKNOWN
                ),
                PaymentStatus.RISK_REVIEW, Set.of(
                        PaymentStatus.CREATED,
                        PaymentStatus.REJECTED
                ),
                PaymentStatus.AUTHORIZED, Set.of(
                        PaymentStatus.CAPTURED,
                        PaymentStatus.UNKNOWN,
                        PaymentStatus.VOIDED
                ),
                PaymentStatus.UNKNOWN, Set.of(
                        PaymentStatus.AUTHORIZED,
                        PaymentStatus.CAPTURED,
                        PaymentStatus.FAILED
                ),
                PaymentStatus.CAPTURED, Set.of(
                        PaymentStatus.PARTIALLY_REFUNDED,
                        PaymentStatus.REFUNDED
                )
        );

        for (PaymentStatus from : PaymentStatus.values()) {
            for (PaymentStatus to : PaymentStatus.values()) {

                boolean expected = allowedTransitions
                        .getOrDefault(from, Set.of())
                        .contains(to);

                assertEquals(
                        expected,
                        stateMachine.canTransition(from, to),
                        "Unexpected transition: " + from + " -> " + to
                );
            }
        }
    }

}