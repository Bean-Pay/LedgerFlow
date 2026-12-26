
package com.ledgerflow.core.payment;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;



import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "idempotency_keys",
        schema = "payment",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uq_merchant_idem_key",
                        columnNames = {"merchant_id", "idem_key"}
                )
        }
)
public class IdempotencyKey {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "merchant_id", nullable = false)
    private UUID merchantId;

    @Column(name = "idem_key", nullable = false, length = 255)
    private String idemKey;

    @Column(name = "request_hash", nullable = false, length = 64)
    private String requestHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private IdempotencyStatus status;

    @Column(name = "response_code")
    private Integer responseCode;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "response_body", columnDefinition = "jsonb")
    private JsonNode responseBody;

    @Column(name = "payment_id")
    private UUID paymentId;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    protected IdempotencyKey() {
        // Required by JPA
    }

    public UUID getId() {
        return id;
    }

    public UUID getMerchantId() {
        return merchantId;
    }

    public String getIdemKey() {
        return idemKey;
    }

    public String getRequestHash() {
        return requestHash;
    }

    public IdempotencyStatus getStatus() {
        return status;
    }

    public Integer getResponseCode() {
        return responseCode;
    }

    public JsonNode getResponseBody() {
        return responseBody;
    }

    public UUID getPaymentId() {
        return paymentId;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }


    public void markDone(
            int responseCode,
            JsonNode responseBody,
            UUID paymentId
    ) {
        if (this.status != IdempotencyStatus.IN_PROGRESS) {
            throw new IllegalStateException(
                    "Only an IN_PROGRESS key can be marked DONE"
            );
        }

        if (responseCode < 100 || responseCode > 599) {
            throw new IllegalArgumentException(
                    "Invalid HTTP response code"
            );
        }

        if (responseBody == null || responseBody.isNull()) {
            throw new IllegalArgumentException(
                    "Response body cannot be null"
            );
        }

        if (paymentId == null) {
            throw new IllegalArgumentException(
                    "Payment ID cannot be null"
            );
        }

        this.status = IdempotencyStatus.DONE;
        this.responseCode = responseCode;
        this.responseBody = responseBody;
        this.paymentId = paymentId;
    }

    public void linkPayment(UUID paymentId) {
        if (this.status != IdempotencyStatus.IN_PROGRESS) {
            throw new IllegalStateException(
                    "Payment can only be linked to an IN_PROGRESS key"
            );
        }

        if (paymentId == null) {
            throw new IllegalArgumentException("Payment ID cannot be null");
        }

        if (this.paymentId != null && !this.paymentId.equals(paymentId)) {
            throw new IllegalStateException(
                    "Idempotency key is already linked to another payment"
            );
        }

        this.paymentId = paymentId;
    }

}
