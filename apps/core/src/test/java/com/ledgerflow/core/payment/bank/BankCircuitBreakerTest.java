
package com.ledgerflow.core.payment.bank;

import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

class BankCircuitBreakerTest {

    @Test
    void shouldOpenCircuitAfterRepeatedBankFailures() {

        // Configure a test Circuit Breaker
        CircuitBreakerConfig config = CircuitBreakerConfig.custom()
                .slidingWindowSize(10)
                .minimumNumberOfCalls(10)
                .failureRateThreshold(50)
                .waitDurationInOpenState(Duration.ofSeconds(10))
                .recordException(new BankFailurePredicate())
                .build();

        CircuitBreaker circuitBreaker =
                CircuitBreaker.of("bank-test", config);

        // Initially, the circuit should be CLOSED
        assertEquals(
                CircuitBreaker.State.CLOSED,
                circuitBreaker.getState()
        );

        // Simulate 10 bank timeouts
        for (int i = 0; i < 10; i++) {

            assertThrows(
                    BankTimeoutException.class,
                    () -> circuitBreaker.executeSupplier(() -> {
                        throw new BankTimeoutException(
                                "Bank timed out",
                                new RuntimeException()
                        );
                    })
            );
        }

        // 10 failures out of 10 calls = 100% failure rate
        assertEquals(
                CircuitBreaker.State.OPEN,
                circuitBreaker.getState()
        );

        // A new request should be rejected immediately
        assertThrows(
                CallNotPermittedException.class,
                () -> circuitBreaker.executeSupplier(
                        () -> "This request should not execute"
                )
        );
    }


    @Test
    void shouldCloseCircuitAfterSuccessfulHalfOpenCalls() {

        CircuitBreakerConfig config = CircuitBreakerConfig.custom()
                .slidingWindowSize(10)
                .minimumNumberOfCalls(10)
                .failureRateThreshold(50)
                .waitDurationInOpenState(Duration.ofSeconds(10))
                .permittedNumberOfCallsInHalfOpenState(3)
                .recordException(new BankFailurePredicate())
                .build();

        CircuitBreaker circuitBreaker =
                CircuitBreaker.of("bank-recovery-test", config);

        // First, cause 10 failures to OPEN the circuit
        for (int i = 0; i < 10; i++) {
            assertThrows(
                    BankTimeoutException.class,
                    () -> circuitBreaker.executeSupplier(() -> {
                        throw new BankTimeoutException(
                                "Bank timed out",
                                new RuntimeException()
                        );
                    })
            );
        }

        assertEquals(
                CircuitBreaker.State.OPEN,
                circuitBreaker.getState()
        );

        // Simulate the waiting period expiring
        circuitBreaker.transitionToHalfOpenState();

        assertEquals(
                CircuitBreaker.State.HALF_OPEN,
                circuitBreaker.getState()
        );

        // Simulate 3 successful bank calls
        for (int i = 0; i < 3; i++) {
            String response = circuitBreaker.executeSupplier(() -> "SUCCESS");
            assertEquals("SUCCESS", response);
        }

        // All 3 calls succeeded, so the circuit should close
        assertEquals(
                CircuitBreaker.State.CLOSED,
                circuitBreaker.getState()
        );
    }

}
