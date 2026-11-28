
package com.ledgerflow.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MoneyTest {

    @Test
    void shouldAddMoney() {
        Money result = new Money(5000).add(new Money(3000));

        assertEquals(8000, result.amountMinor());
    }

    @Test
    void shouldSubtractMoney() {
        Money result = new Money(10000).subtract(new Money(3000));

        assertEquals(7000, result.amountMinor());
    }

    @Test
    void shouldCalculateFee() {
        Money result = new Money(100000).calculateFee(200);

        assertEquals(2000, result.amountMinor());
    }

    @Test
    void shouldRoundFeeHalfUp() {
        Money result = new Money(105).calculateFee(1000);

        assertEquals(11, result.amountMinor());
    }

    @Test
    void shouldRejectInvalidFee() {
        assertThrows(IllegalArgumentException.class,
                () -> new Money(10000).calculateFee(10001));
    }

    @Test
    void shouldDetectAdditionOverflow() {
        assertThrows(ArithmeticException.class,
                () -> new Money(Long.MAX_VALUE).add(new Money(1)));
    }
}
