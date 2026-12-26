
package com.ledgerflow.core.payment;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class PaymentAttemptRecoveryService {

    private final IdempotencyRepository idempotencyRepository;
    private final PaymentRepository paymentRepository;

    public PaymentAttemptRecoveryService(
            IdempotencyRepository idempotencyRepository,
            PaymentRepository paymentRepository
    ) {
        this.idempotencyRepository = idempotencyRepository;
        this.paymentRepository = paymentRepository;
    }

    @Transactional
    public void releaseUnsentAttempt(
            UUID merchantId,
            String idemKey,
            UUID paymentId
    ) {
        IdempotencyKey key = idempotencyRepository
                .findByMerchantIdAndIdemKey(merchantId, idemKey)
                .orElseThrow(() -> new IllegalStateException(
                        "Idempotency key not found"
                ));

        if (key.getStatus() != IdempotencyStatus.IN_PROGRESS) {
            throw new IllegalStateException(
                    "Only an IN_PROGRESS attempt can be released"
            );
        }

        if (!paymentId.equals(key.getPaymentId())) {
            throw new IllegalStateException(
                    "Idempotency key is not linked to this payment"
            );
        }

        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new IllegalStateException(
                        "Payment not found"
                ));

        if (payment.getStatus() != PaymentStatus.CREATED) {
            throw new IllegalStateException(
                    "Only a CREATED payment can be released"
            );
        }

        // Remove the foreign-key reference first.
        idempotencyRepository.delete(key);
        idempotencyRepository.flush();

        // Delete the unsent payment.
        paymentRepository.delete(payment);
    }
}
