
package com.ledgerflow.core.merchant;

import java.time.Instant;
import java.time.LocalTime;
import java.util.UUID;

public record MerchantResponse(
        UUID id,
        String name,
        String email,
        MerchantStatus status,
        int feeBps,
        LocalTime settlementCutoff,
        Instant createdAt,
        Instant updatedAt
) {

    public static MerchantResponse from(Merchant merchant) {
        return new MerchantResponse(
                merchant.getId(),
                merchant.getName(),
                merchant.getEmail(),
                merchant.getStatus(),
                merchant.getFeeBps(),
                merchant.getSettlementCutoff(),
                merchant.getCreatedAt(),
                merchant.getUpdatedAt()
        );
    }
}
