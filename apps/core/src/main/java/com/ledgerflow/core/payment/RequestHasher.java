
package com.ledgerflow.core.payment;

import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

@Component
public class RequestHasher {

    private final ObjectMapper objectMapper;

    public RequestHasher(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public String hash(
            long amountMinor,
            String currency,
            String orderRef
    ) {
        CanonicalPaymentRequest request =
                new CanonicalPaymentRequest(
                        amountMinor,
                        currency,
                        orderRef
                );

        try {
            byte[] canonicalJson =
                    objectMapper.writeValueAsBytes(request);

            MessageDigest digest =
                    MessageDigest.getInstance("SHA-256");

            byte[] hash = digest.digest(canonicalJson);

            return HexFormat.of().formatHex(hash);

        } catch (JsonProcessingException |
                 NoSuchAlgorithmException exception) {

            throw new IllegalStateException(
                    "Unable to generate payment request hash",
                    exception
            );
        }
    }

    @JsonPropertyOrder({
            "amountMinor",
            "currency",
            "orderRef"
    })
    private record CanonicalPaymentRequest(
            long amountMinor,
            String currency,
            String orderRef
    ) {
    }
}
