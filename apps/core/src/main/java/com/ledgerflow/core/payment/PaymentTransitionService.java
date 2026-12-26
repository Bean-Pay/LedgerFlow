
package com.ledgerflow.core.payment;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class PaymentTransitionService {

    private final PaymentRepository paymentRepository;
    private final PaymentEventRepository paymentEventRepository;
    private final PaymentStateMachine paymentStateMachine;

    public PaymentTransitionService(
            PaymentRepository paymentRepository,
            PaymentEventRepository paymentEventRepository,
            PaymentStateMachine paymentStateMachine
    ) {
        this.paymentRepository = paymentRepository;
        this.paymentEventRepository = paymentEventRepository;
        this.paymentStateMachine = paymentStateMachine;
    }

    @Transactional
    public Payment transition(
            UUID paymentId,
            PaymentStatus targetStatus,
            String reason,
            String actor
    ) {

        // 1. Find the payment
        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Payment not found: " + paymentId
                        )
                );

        // 2. Remember the current status
        PaymentStatus previousStatus = payment.getStatus();

        // 3. Validate the transition
        paymentStateMachine.validateTransition(
                previousStatus,
                targetStatus
        );

        // 4. Update payment status
        payment.setStatus(targetStatus);

        // 5. Create the history event
        PaymentEvent event = new PaymentEvent(
                payment.getId(),
                previousStatus,
                targetStatus,
                reason,
                actor
        );

        // 6. Save the event
        paymentEventRepository.save(event);

        // 7. Return updated payment
        return payment;
    }
}
