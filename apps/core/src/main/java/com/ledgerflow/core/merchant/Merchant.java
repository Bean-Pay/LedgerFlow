
package com.ledgerflow.core.merchant;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalTime;
import java.util.UUID;

@Entity
@Table(name = "merchants", schema = "merchant")
public class Merchant {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String email;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private MerchantStatus status = MerchantStatus.PENDING;

    @Column(name = "fee_bps", nullable = false)
    private int feeBps;

    @Column(name = "settlement_cutoff", nullable = false)
    private LocalTime settlementCutoff;

    @Column(name = "created_at", insertable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", insertable = false, updatable = false)
    private Instant updatedAt;

    @Version
    private Long version;

    protected Merchant() {
        // Required by JPA
    }

    public Merchant(String name, String email, int feeBps,
                    LocalTime settlementCutoff) {
        this.name = name;
        this.email = email;
        this.feeBps = feeBps;
        this.settlementCutoff = settlementCutoff;
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public MerchantStatus getStatus() {
        return status;
    }

    public void setStatus(MerchantStatus status) {
        this.status = status;
    }

    public int getFeeBps() {
        return feeBps;
    }

    public void setFeeBps(int feeBps) {
        this.feeBps = feeBps;
    }

    public LocalTime getSettlementCutoff() {
        return settlementCutoff;
    }

    public void setSettlementCutoff(LocalTime settlementCutoff) {
        this.settlementCutoff = settlementCutoff;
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
}
