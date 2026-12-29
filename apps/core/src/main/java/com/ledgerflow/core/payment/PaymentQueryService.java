package com.ledgerflow.core.payment;

import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.jpa.domain.Specification;

import jakarta.persistence.criteria.Predicate;

import java.time.Instant;
import java.util.ArrayList;

import java.time.Instant;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class PaymentQueryService {

    private final PaymentRepository paymentRepository;
    private final PaymentEventRepository paymentEventRepository;

    public PaymentQueryService(
            PaymentRepository paymentRepository,
            PaymentEventRepository paymentEventRepository
    ) {
        this.paymentRepository = paymentRepository;
        this.paymentEventRepository = paymentEventRepository;
    }

    @Transactional(readOnly = true)
    public Optional<PaymentDetailsResponse> getPayment(
            UUID paymentId,
            UUID merchantId
    ) {

        return paymentRepository
                .findByIdAndMerchantId(paymentId, merchantId)
                .map(payment -> {

                    List<PaymentEventResponse> events =
                            paymentEventRepository
                                    .findByPaymentIdOrderByCreatedAtAsc(
                                            payment.getId()
                                    )
                                    .stream()
                                    .map(event -> new PaymentEventResponse(
                                            event.getFromStatus(),
                                            event.getToStatus(),
                                            event.getReason(),
                                            event.getActor(),
                                            event.getCreatedAt()
                                    ))
                                    .toList();

                    return new PaymentDetailsResponse(
                            payment.getId(),
                            payment.getAmountMinor(),
                            payment.getCurrency(),
                            payment.getStatus(),
                            payment.getOrderRef(),
                            payment.getBankRef(),
                            payment.getFailureCode(),
                            payment.getCreatedAt(),
                            payment.getUpdatedAt(),
                            events
                    );
                });
    }


    @Transactional(readOnly = true)
    public PaymentPageResponse listPayments(
            UUID merchantId,
            PaymentStatus status,
            Instant fromDate,
            Instant toDate,
            Pageable pageable
    ) {

        Specification<Payment> specification =
                (root, query, criteriaBuilder) -> {

                    List<Predicate> predicates = new ArrayList<>();

                    // Always restrict payments to this merchant
                    predicates.add(
                            criteriaBuilder.equal(
                                    root.get("merchantId"),
                                    merchantId
                            )
                    );

                    // Apply status filter only when provided
                    if (status != null) {
                        predicates.add(
                                criteriaBuilder.equal(
                                        root.get("status"),
                                        status
                                )
                        );
                    }

                    // Apply starting date filter
                    if (fromDate != null) {
                        predicates.add(
                                criteriaBuilder.greaterThanOrEqualTo(
                                        root.<Instant>get("createdAt"),
                                        fromDate
                                )
                        );
                    }

                    // Apply ending date filter
                    if (toDate != null) {
                        predicates.add(
                                criteriaBuilder.lessThan(
                                        root.<Instant>get("createdAt"),
                                        toDate
                                )
                        );
                    }

                    return criteriaBuilder.and(
                            predicates.toArray(new Predicate[0])
                    );
                };

        Pageable sortedPageable = PageRequest.of(
                pageable.getPageNumber(),
                pageable.getPageSize(),
                Sort.by(
                        Sort.Order.desc("createdAt"),
                        Sort.Order.desc("id")
                )
        );

        Page<Payment> paymentPage =
                paymentRepository.findAll(
                        specification,
                        sortedPageable
                );

        List<PaymentSummaryResponse> payments =
                paymentPage.getContent()
                        .stream()
                        .map(payment -> new PaymentSummaryResponse(
                                payment.getId(),
                                payment.getAmountMinor(),
                                payment.getCurrency(),
                                payment.getStatus(),
                                payment.getOrderRef(),
                                payment.getBankRef(),
                                payment.getFailureCode(),
                                payment.getCreatedAt(),
                                payment.getUpdatedAt()
                        ))
                        .toList();

        return new PaymentPageResponse(
                payments,
                paymentPage.getNumber(),
                paymentPage.getSize(),
                paymentPage.getTotalElements(),
                paymentPage.getTotalPages(),
                paymentPage.isLast()
        );
    }
}