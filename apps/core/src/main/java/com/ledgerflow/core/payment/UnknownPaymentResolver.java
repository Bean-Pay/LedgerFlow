
package com.ledgerflow.core.payment;

import com.ledgerflow.core.payment.bank.BankClient;
import com.ledgerflow.core.payment.bank.dto.BankResponse;
import com.ledgerflow.core.payment.bank.dto.BankTransactionStatus;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Objects;

@Service
public class UnknownPaymentResolver {

    private static final Logger log =
            LoggerFactory.getLogger(UnknownPaymentResolver.class);

    private final PaymentRepository paymentRepository;
    private final BankClient bankClient;
    private final PaymentTransitionService transitionService;

    public UnknownPaymentResolver(
            PaymentRepository paymentRepository,
            BankClient bankClient,
            PaymentTransitionService transitionService
    ) {
        this.paymentRepository = paymentRepository;
        this.bankClient = bankClient;
        this.transitionService = transitionService;
    }

    @Scheduled(
            fixedDelayString =
                    "${ledgerflow.payment.unknown-resolver.fixed-delay:30000}"
    )
    public void resolveUnknownPayments() {

        List<Payment> unknownPayments =
                paymentRepository.findByStatusAndBankRefIsNotNull(
                        PaymentStatus.UNKNOWN
                );

        for (Payment payment : unknownPayments) {
            try {
                resolvePayment(payment);
            } catch (RuntimeException exception) {
                log.warn(
                        "Could not resolve payment {}: {}",
                        payment.getId(),
                        exception.getMessage()
                );
            }
        }
    }

    private void resolvePayment(Payment payment) {

        BankResponse response =
                bankClient.getTransaction(payment.getBankRef());

        if (!isValidResponse(payment, response)) {
            log.warn(
                    "Bank response did not match payment {}",
                    payment.getId()
            );
            return;
        }

        PaymentStatus targetStatus = switch (response.status()) {
            case APPROVED -> PaymentStatus.AUTHORIZED;
            case CAPTURED -> PaymentStatus.CAPTURED;
            case DECLINED -> PaymentStatus.FAILED;
        };

        transitionService.transition(
                payment.getId(),
                targetStatus,
                "Recovered payment status from bank transaction inquiry",
                "BANK"
        );

        log.info(
                "Recovered payment {} from UNKNOWN to {}",
                payment.getId(),
                targetStatus
        );
    }

    private boolean isValidResponse(
            Payment payment,
            BankResponse response
    ) {

        return response != null
                && Objects.equals(
                payment.getBankRef(),
                response.bankRef()
        )
                && payment.getAmountMinor() == response.amountMinor()
                && Objects.equals(
                payment.getCurrency(),
                response.currency()
        )
                && response.status() != null;
    }
}
