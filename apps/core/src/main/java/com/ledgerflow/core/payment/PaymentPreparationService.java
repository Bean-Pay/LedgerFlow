
package com.ledgerflow.core.payment;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class PaymentPreparationService {

    private final PaymentRepository paymentRepository;
    private final IdempotencyService idempotencyService;

    public PaymentPreparationService(
            PaymentRepository paymentRepository,
            IdempotencyService idempotencyService
    ) {
        this.paymentRepository = paymentRepository;
        this.idempotencyService = idempotencyService;
    }

    @Transactional
    public Payment preparePayment(
            UUID merchantId,
            String idemKey,
            long amountMinor,
            String currency,
            String orderRef
    ) {

        // 1. Create the payment
        Payment payment = new Payment(
                merchantId,
                amountMinor,
                currency,
                orderRef
        );

        // 2. Save payment and obtain its generated ID
        Payment savedPayment = paymentRepository.save(payment);

        // 3. Link payment ID to the idempotency record
        idempotencyService.linkPayment(
                merchantId,
                idemKey,
                savedPayment.getId()
        );

        // 4. Return the prepared payment
        return savedPayment;
    }
}
