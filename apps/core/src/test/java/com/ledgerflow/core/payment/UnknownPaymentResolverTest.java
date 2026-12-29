
package com.ledgerflow.core.payment;

import com.ledgerflow.core.payment.bank.BankClient;
import com.ledgerflow.core.payment.bank.dto.BankResponse;
import com.ledgerflow.core.payment.bank.dto.BankTransactionStatus;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UnknownPaymentResolverTest {

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private BankClient bankClient;

    @Mock
    private PaymentTransitionService transitionService;

    @InjectMocks
    private UnknownPaymentResolver resolver;

    @Test
    void shouldRecoverUnknownPaymentAsAuthorized() {

        Payment payment = createUnknownPayment();

        when(paymentRepository.findByStatusAndBankRefIsNotNull(
                PaymentStatus.UNKNOWN
        )).thenReturn(List.of(payment));

        when(bankClient.getTransaction("BANK-123"))
                .thenReturn(bankResponse(
                        "BANK-123",
                        BankTransactionStatus.APPROVED,
                        50000,
                        "INR"
                ));

        resolver.resolveUnknownPayments();

        verify(transitionService).transition(
                payment.getId(),
                PaymentStatus.AUTHORIZED,
                "Recovered payment status from bank transaction inquiry",
                "BANK"
        );
    }

    @Test
    void shouldRecoverUnknownPaymentAsCaptured() {

        Payment payment = createUnknownPayment();

        when(paymentRepository.findByStatusAndBankRefIsNotNull(
                PaymentStatus.UNKNOWN
        )).thenReturn(List.of(payment));

        when(bankClient.getTransaction("BANK-123"))
                .thenReturn(bankResponse(
                        "BANK-123",
                        BankTransactionStatus.CAPTURED,
                        50000,
                        "INR"
                ));

        resolver.resolveUnknownPayments();

        verify(transitionService).transition(
                payment.getId(),
                PaymentStatus.CAPTURED,
                "Recovered payment status from bank transaction inquiry",
                "BANK"
        );
    }

    @Test
    void shouldRecoverUnknownPaymentAsFailedWhenBankDeclines() {

        Payment payment = createUnknownPayment();

        when(paymentRepository.findByStatusAndBankRefIsNotNull(
                PaymentStatus.UNKNOWN
        )).thenReturn(List.of(payment));

        when(bankClient.getTransaction("BANK-123"))
                .thenReturn(bankResponse(
                        "BANK-123",
                        BankTransactionStatus.DECLINED,
                        50000,
                        "INR"
                ));

        resolver.resolveUnknownPayments();

        verify(transitionService).transition(
                payment.getId(),
                PaymentStatus.FAILED,
                "Recovered payment status from bank transaction inquiry",
                "BANK"
        );
    }

    @Test
    void shouldNotTransitionWhenBankReferenceDoesNotMatch() {

        Payment payment = createUnknownPayment();

        when(paymentRepository.findByStatusAndBankRefIsNotNull(
                PaymentStatus.UNKNOWN
        )).thenReturn(List.of(payment));

        when(bankClient.getTransaction("BANK-123"))
                .thenReturn(bankResponse(
                        "WRONG-REF",
                        BankTransactionStatus.APPROVED,
                        50000,
                        "INR"
                ));

        resolver.resolveUnknownPayments();

        verifyNoInteractions(transitionService);
    }

    @Test
    void shouldNotTransitionWhenAmountDoesNotMatch() {

        Payment payment = createUnknownPayment();

        when(paymentRepository.findByStatusAndBankRefIsNotNull(
                PaymentStatus.UNKNOWN
        )).thenReturn(List.of(payment));

        when(bankClient.getTransaction("BANK-123"))
                .thenReturn(bankResponse(
                        "BANK-123",
                        BankTransactionStatus.APPROVED,
                        99999,
                        "INR"
                ));

        resolver.resolveUnknownPayments();

        verifyNoInteractions(transitionService);
    }

    @Test
    void shouldNotTransitionWhenBankResponseIsNull() {

        Payment payment = createUnknownPayment();

        when(paymentRepository.findByStatusAndBankRefIsNotNull(
                PaymentStatus.UNKNOWN
        )).thenReturn(List.of(payment));

        when(bankClient.getTransaction("BANK-123"))
                .thenReturn(null);

        resolver.resolveUnknownPayments();

        verifyNoInteractions(transitionService);
    }

    @Test
    void shouldContinueProcessingWhenBankLookupThrowsException() {

        Payment firstPayment = createUnknownPayment();
        Payment secondPayment = createUnknownPayment();

        when(paymentRepository.findByStatusAndBankRefIsNotNull(
                PaymentStatus.UNKNOWN
        )).thenReturn(List.of(firstPayment, secondPayment));

        when(bankClient.getTransaction("BANK-123"))
                .thenThrow(new RuntimeException("Bank unavailable"))
                .thenReturn(bankResponse(
                        "BANK-123",
                        BankTransactionStatus.APPROVED,
                        50000,
                        "INR"
                ));

        resolver.resolveUnknownPayments();

        verify(transitionService).transition(
                secondPayment.getId(),
                PaymentStatus.AUTHORIZED,
                "Recovered payment status from bank transaction inquiry",
                "BANK"
        );

        verify(transitionService, never()).transition(
                eq(firstPayment.getId()),
                any(),
                anyString(),
                anyString()
        );
    }

    private Payment createUnknownPayment() {

        Payment payment = new Payment(
                UUID.randomUUID(),
                50000,
                "INR",
                "ORDER-123"
        );

        UUID paymentId = UUID.randomUUID();

        ReflectionTestUtils.setField(payment, "id", paymentId);

        payment.setStatus(PaymentStatus.UNKNOWN);
        payment.setBankRef("BANK-123");

        return payment;
    }

    private BankResponse bankResponse(
            String bankRef,
            BankTransactionStatus status,
            long amountMinor,
            String currency
    ) {

        return new BankResponse(
                bankRef,
                status,
                amountMinor,
                currency,
                Instant.now()
        );
    }
}
