
package com.ledgerflow.core.payment;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class PaymentFinalizationService {

    private final PaymentTransitionService transitionService;
    private final IdempotencyService idempotencyService;

    public PaymentFinalizationService(
            PaymentTransitionService transitionService,
            IdempotencyService idempotencyService
    ) {
        this.transitionService = transitionService;
        this.idempotencyService = idempotencyService;
    }

    @Transactional
    public Payment recordProgress(
            UUID paymentId,
            PaymentStatus targetStatus,
            String reason,
            String actor,
            String bankRef,
            String failureCode
    ) {
        Payment payment = transitionService.transition(
                paymentId, targetStatus, reason, actor
        );

        if (bankRef != null) {
            payment.setBankRef(bankRef);
        }

        if (failureCode != null) {
            payment.setFailureCode(failureCode);
        }

        return payment;
    }

    @Transactional
    public Payment finalizePayment(
            UUID paymentId,
            UUID merchantId,
            String idemKey,
            PaymentStatus targetStatus,
            String reason,
            String actor,
            String bankRef,
            String failureCode,
            int responseCode,
            JsonNode responseBody
    ) {

        // 1. Update payment status and create its event.
        Payment payment = transitionService.transition(
                paymentId,
                targetStatus,
                reason,
                actor
        );

        // 2. Save bank reference when available.
        if (bankRef != null) {
            payment.setBankRef(bankRef);
        }

        // 3. Save failure code when available.
        if (failureCode != null) {
            payment.setFailureCode(failureCode);
        }

        // 4. Complete the idempotency record.
        idempotencyService.completeRequest(
                merchantId,
                idemKey,
                responseCode,
                responseBody,
                paymentId
        );

        return payment;
    }
}
