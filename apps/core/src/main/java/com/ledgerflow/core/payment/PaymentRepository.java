
package com.ledgerflow.core.payment;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;

import java.util.Optional;
import java.util.UUID;

public interface PaymentRepository
        extends JpaRepository<Payment, UUID>,
        JpaSpecificationExecutor<Payment> {

    Optional<Payment> findByIdAndMerchantId(
            UUID paymentId,
            UUID merchantId
    );

    List<Payment> findByStatusAndBankRefIsNotNull(PaymentStatus status);
}
