package com.ledgerflow.core.payment;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "payments", schema = "payment")
public class Payment {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "merchant_id", nullable = false)
    private UUID merchantId;

    @Column(name = "amount_minor", nullable = false)
    private long amountMinor;

    @Column(nullable = false, length = 3)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private PaymentStatus status = PaymentStatus.CREATED;

    @Column(name = "order_ref")
    private String orderRef;

    @Column(name = "bank_ref")
    private String bankRef;

    @Column(name = "failure_code", length = 100)
    private String failureCode;

    @Column(name = "created_at", insertable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", insertable = false, updatable = false)
    private Instant updatedAt;

    @Version
    private Long version;

    protected Payment() {
        // Required by JPA
    }

    public Payment(UUID merchantId, long amountMinor,
                   String currency, String orderRef) {
        this.merchantId = merchantId;
        this.amountMinor = amountMinor;
        this.currency = currency;
        this.orderRef = orderRef;
    }

    public UUID getId() {
        return id;
    }

    public UUID getMerchantId() {
        return merchantId;
    }

    public long getAmountMinor() {
        return amountMinor;
    }

    public String getCurrency() {
        return currency;
    }

    public PaymentStatus getStatus() {
        return status;
    }

    public String getOrderRef() {
        return orderRef;
    }

    public String getBankRef() {
        return bankRef;
    }

    public String getFailureCode() {
        return failureCode;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Long getVersion() {
        return version;
    }

    public void setStatus(PaymentStatus status) {
        this.status = status;
    }

    public void setBankRef(String bankRef) {
        this.bankRef = bankRef;
    }

    public void setFailureCode(String failureCode) {
        this.failureCode = failureCode;
    }
}