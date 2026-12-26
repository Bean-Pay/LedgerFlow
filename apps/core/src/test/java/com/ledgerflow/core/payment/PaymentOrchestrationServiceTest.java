
package com.ledgerflow.core.payment;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ledgerflow.core.payment.bank.BankClient;
import com.ledgerflow.core.payment.bank.BankTimeoutException;
import com.ledgerflow.core.payment.bank.dto.BankResponse;
import com.ledgerflow.core.payment.bank.dto.BankTransactionStatus;
import com.ledgerflow.core.risk.RiskAssessmentResult;
import com.ledgerflow.core.risk.RiskDecision;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.net.SocketTimeoutException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@DataJpaTest
@AutoConfigureTestDatabase(
        replace = AutoConfigureTestDatabase.Replace.NONE
)
@Import({
        PaymentOrchestrationService.class,
        PaymentPreparationService.class,
        PaymentFinalizationService.class,
        PaymentTransitionService.class,
        PaymentStateMachine.class,
        IdempotencyService.class,
        IdempotencyClaimService.class,
        RequestHasher.class,
        PaymentAttemptRecoveryService.class,
        PaymentOrchestrationServiceTest.TestConfig.class
})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class PaymentOrchestrationServiceTest {

    @Autowired
    private PaymentOrchestrationService orchestrationService;

    @Autowired
    private IdempotencyService idempotencyService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private BankClient bankClient;

    @MockitoBean
    private PaymentRiskAssessmentService riskAssessmentService;

    private UUID merchantId;
    private String idemKey;
    private static final long AMOUNT = 50000L;
    private static final String CURRENCY = "INR";
    private static final String ORDER_REF = "ORDER-ORCHESTRATION";

    @TestConfiguration
    static class TestConfig {

        @Bean
        ObjectMapper objectMapper() {
            return new ObjectMapper();
        }
    }

    @BeforeEach
    void setUp() {

        merchantId = UUID.randomUUID();
        idemKey = "orchestration-" + UUID.randomUUID();

        jdbcTemplate.update("""
                INSERT INTO merchant.merchants (
                    id, name, email, status, fee_bps, settlement_cutoff
                )
                VALUES (?, ?, ?, 'ACTIVE', 200, '18:00:00')
                """,
                merchantId,
                "Orchestration Test Merchant",
                "orchestration-" + merchantId + "@example.com"
        );

        when(riskAssessmentService.assess(any(Payment.class)))
                .thenReturn(new RiskAssessmentResult(
                        10,
                        RiskDecision.ALLOW,
                        List.of()
                ));
    }

    @AfterEach
    void cleanUp() {

        jdbcTemplate.update("""
                DELETE FROM payment.payment_events
                WHERE payment_id IN (
                    SELECT id FROM payment.payments
                    WHERE merchant_id = ?
                )
                """, merchantId);

        jdbcTemplate.update(
                "DELETE FROM payment.idempotency_keys WHERE merchant_id = ?",
                merchantId
        );

        jdbcTemplate.update(
                "DELETE FROM payment.payments WHERE merchant_id = ?",
                merchantId
        );

        jdbcTemplate.update(
                "DELETE FROM merchant.merchants WHERE id = ?",
                merchantId
        );
    }

    private PaymentOrchestrationResult process() {
        return orchestrationService.processPayment(
                merchantId,
                idemKey,
                AMOUNT,
                CURRENCY,
                ORDER_REF
        );
    }

    private String getPaymentStatus() {
        return jdbcTemplate.queryForObject("""
                SELECT status
                FROM payment.payments
                WHERE merchant_id = ?
                """,
                String.class,
                merchantId
        );
    }

    private String getIdempotencyStatus() {
        return jdbcTemplate.queryForObject("""
                SELECT status
                FROM payment.idempotency_keys
                WHERE merchant_id = ? AND idem_key = ?
                """,
                String.class,
                merchantId,
                idemKey
        );
    }

    private int getEventCount() {
        return jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM payment.payment_events e
                JOIN payment.payments p ON p.id = e.payment_id
                WHERE p.merchant_id = ?
                """,
                Integer.class,
                merchantId
        );
    }

    @Test
    void shouldCapturePaymentWhenBankApproves() {

        when(bankClient.authorize(any()))
                .thenReturn(new BankResponse(
                        "BANK-REF-001",
                        BankTransactionStatus.APPROVED,
                        AMOUNT,
                        CURRENCY,
                        Instant.now()
                ));

        when(bankClient.capture("BANK-REF-001"))
                .thenReturn(new BankResponse(
                        "BANK-REF-001",
                        BankTransactionStatus.CAPTURED,
                        AMOUNT,
                        CURRENCY,
                        Instant.now()
                ));

        PaymentOrchestrationResult result = process();

        assertThat(result.responseCode()).isEqualTo(200);
        assertThat(getPaymentStatus()).isEqualTo("CAPTURED");
        assertThat(getIdempotencyStatus()).isEqualTo("DONE");
        assertThat(getEventCount()).isEqualTo(2);

        verify(bankClient).authorize(any());
        verify(bankClient).capture("BANK-REF-001");
    }

    @Test
    void shouldFailPaymentWhenBankDeclines() {

        when(bankClient.authorize(any()))
                .thenReturn(new BankResponse(
                        "BANK-REF-002",
                        BankTransactionStatus.DECLINED,
                        AMOUNT,
                        CURRENCY,
                        Instant.now()
                ));

        PaymentOrchestrationResult result = process();

        assertThat(result.responseCode()).isEqualTo(422);
        assertThat(getPaymentStatus()).isEqualTo("FAILED");
        assertThat(getIdempotencyStatus()).isEqualTo("DONE");
        assertThat(getEventCount()).isEqualTo(1);

        verify(bankClient).authorize(any());
    }

    @Test
    void shouldMarkPaymentUnknownWhenBankTimesOut() {

        when(bankClient.authorize(any()))
                .thenThrow(new BankTimeoutException(
                        "Bank authorization timed out",
                        new SocketTimeoutException()
                ));

        PaymentOrchestrationResult result = process();

        assertThat(result.responseCode()).isEqualTo(202);
        assertThat(getPaymentStatus()).isEqualTo("UNKNOWN");
        assertThat(getIdempotencyStatus()).isEqualTo("DONE");
        assertThat(getEventCount()).isEqualTo(1);

        verify(bankClient).authorize(any());
    }

    @Test
    void shouldMarkPaymentUnknownWhenApprovedResponseHasNoBankReference() {

        when(bankClient.authorize(any()))
                .thenReturn(new BankResponse(
                        null,
                        BankTransactionStatus.APPROVED,
                        AMOUNT,
                        CURRENCY,
                        Instant.now()
                ));

        PaymentOrchestrationResult result = process();

        assertThat(result.responseCode()).isEqualTo(202);
        assertThat(getPaymentStatus()).isEqualTo("UNKNOWN");
        assertThat(getIdempotencyStatus()).isEqualTo("DONE");
        assertThat(getEventCount()).isEqualTo(1);

        verify(bankClient).authorize(any());
    }

    @Test
    void shouldReleaseAttemptWhenCircuitBreakerIsOpen() {

        CallNotPermittedException exception =
                mock(CallNotPermittedException.class);

        when(bankClient.authorize(any()))
                .thenThrow(exception);

        PaymentOrchestrationResult result = process();

        assertThat(result.responseCode()).isEqualTo(503);

        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM payment.payments
                WHERE merchant_id = ?
                """,
                Integer.class,
                merchantId
        )).isZero();

        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM payment.idempotency_keys
                WHERE merchant_id = ? AND idem_key = ?
                """,
                Integer.class,
                merchantId,
                idemKey
        )).isZero();

        assertThat(idempotencyService.checkRequest(
                merchantId,
                idemKey,
                AMOUNT,
                CURRENCY,
                ORDER_REF
        ).outcome()).isEqualTo(IdempotencyOutcome.NEW);

        verify(bankClient).authorize(any());
    }

    @Test
    void shouldMarkPaymentUnknownWhenCaptureTimesOut() {

        when(bankClient.authorize(any()))
                .thenReturn(new BankResponse(
                        "BANK-REF-003",
                        BankTransactionStatus.APPROVED,
                        AMOUNT,
                        CURRENCY,
                        Instant.now()
                ));

        when(bankClient.capture("BANK-REF-003"))
                .thenThrow(new BankTimeoutException(
                        "Bank capture timed out",
                        new SocketTimeoutException()
                ));

        PaymentOrchestrationResult result = process();

        assertThat(result.responseCode()).isEqualTo(202);
        assertThat(getPaymentStatus()).isEqualTo("UNKNOWN");
        assertThat(getIdempotencyStatus()).isEqualTo("DONE");
        assertThat(getEventCount()).isEqualTo(2);

        verify(bankClient).authorize(any());
        verify(bankClient).capture("BANK-REF-003");
    }

    @Test
    void shouldMarkPaymentUnknownWhenCaptureResponseDoesNotMatchPayment() {

        when(bankClient.authorize(any()))
                .thenReturn(new BankResponse(
                        "BANK-REF-004",
                        BankTransactionStatus.APPROVED,
                        AMOUNT,
                        CURRENCY,
                        Instant.now()
                ));

        when(bankClient.capture("BANK-REF-004"))
                .thenReturn(new BankResponse(
                        "BANK-REF-WRONG",
                        BankTransactionStatus.CAPTURED,
                        AMOUNT,
                        CURRENCY,
                        Instant.now()
                ));

        PaymentOrchestrationResult result = process();

        assertThat(result.responseCode()).isEqualTo(202);
        assertThat(getPaymentStatus()).isEqualTo("UNKNOWN");
        assertThat(getIdempotencyStatus()).isEqualTo("DONE");
        assertThat(getEventCount()).isEqualTo(2);

        verify(bankClient).capture("BANK-REF-004");
    }

}
