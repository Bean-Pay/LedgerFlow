
package com.ledgerflow.core.payment;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RequestHasherTest {

    private RequestHasher requestHasher;

    @BeforeEach
    void setUp() {
        requestHasher = new RequestHasher(new ObjectMapper());
    }

    @Test
    void shouldGenerateSameHashForSameRequest() {

        String firstHash = requestHasher.hash(
                50000L, "INR", "ORDER-101"
        );

        String secondHash = requestHasher.hash(
                50000L, "INR", "ORDER-101"
        );

        assertEquals(firstHash, secondHash);
    }

    @Test
    void shouldGenerateDifferentHashWhenAmountChanges() {

        String firstHash = requestHasher.hash(
                50000L, "INR", "ORDER-101"
        );

        String secondHash = requestHasher.hash(
                60000L, "INR", "ORDER-101"
        );

        assertNotEquals(firstHash, secondHash);
    }

    @Test
    void shouldGenerateDifferentHashWhenCurrencyChanges() {

        String firstHash = requestHasher.hash(
                50000L, "INR", "ORDER-101"
        );

        String secondHash = requestHasher.hash(
                50000L, "USD", "ORDER-101"
        );

        assertNotEquals(firstHash, secondHash);
    }

    @Test
    void shouldGenerateDifferentHashWhenOrderRefChanges() {

        String firstHash = requestHasher.hash(
                50000L, "INR", "ORDER-101"
        );

        String secondHash = requestHasher.hash(
                50000L, "INR", "ORDER-102"
        );

        assertNotEquals(firstHash, secondHash);
    }

    @Test
    void shouldGenerate64CharacterHash() {

        String hash = requestHasher.hash(
                50000L, "INR", "ORDER-101"
        );

        assertEquals(64, hash.length());
    }
}
