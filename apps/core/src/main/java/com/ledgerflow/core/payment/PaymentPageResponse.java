package com.ledgerflow.core.payment;

import java.util.List;

public record PaymentPageResponse(
        List<PaymentSummaryResponse> payments,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean last
) {
}