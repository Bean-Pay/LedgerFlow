package com.ledgerflow.core.payment;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ledgerflow.core.payment.bank.BankClient;
import com.ledgerflow.core.risk.RiskAssessmentResult;
import com.ledgerflow.core.risk.RiskDecision;
import org.springframework.stereotype.Service;

import com.ledgerflow.core.payment.bank.BankCommunicationException;
import com.ledgerflow.core.payment.bank.BankHttpException;
import com.ledgerflow.core.payment.bank.BankTimeoutException;
import com.ledgerflow.core.payment.bank.dto.BankAuthorizeRequest;
import com.ledgerflow.core.payment.bank.dto.BankResponse;
import com.ledgerflow.core.payment.bank.dto.BankTransactionStatus;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
public class PaymentOrchestrationService {

    private final IdempotencyService idempotencyService;
    private final PaymentPreparationService preparationService;
    private final PaymentRiskAssessmentService riskAssessmentService;
    private final PaymentFinalizationService finalizationService;
    private final BankClient bankClient;
    private final PaymentAttemptRecoveryService recoveryService;
    private final ObjectMapper objectMapper;

    public PaymentOrchestrationService(
            IdempotencyService idempotencyService,
            PaymentPreparationService preparationService,
            PaymentRiskAssessmentService riskAssessmentService,
            PaymentFinalizationService finalizationService,
            BankClient bankClient,
            ObjectMapper objectMapper,
            PaymentAttemptRecoveryService recoveryService
    ) {
        this.idempotencyService = idempotencyService;
        this.preparationService = preparationService;
        this.riskAssessmentService = riskAssessmentService;
        this.finalizationService = finalizationService;
        this.bankClient = bankClient;
        this.objectMapper = objectMapper;
        this.recoveryService = recoveryService;
    }

    private Optional<PaymentOrchestrationResult> handleIdempotency(
            UUID merchantId,
            String idemKey,
            long amountMinor,
            String currency,
            String orderRef
    ) {
        IdempotencyResult result = idempotencyService.checkRequest(
                merchantId,
                idemKey,
                amountMinor,
                currency,
                orderRef
        );

        return switch (result.outcome()) {

            case NEW -> Optional.empty();

            case REPLAY -> Optional.of(
                    new PaymentOrchestrationResult(
                            result.responseCode(),
                            result.responseBody()
                    )
            );

            case KEY_REUSED -> Optional.of(
                    new PaymentOrchestrationResult(
                            422,
                            objectMapper.valueToTree(Map.of(
                                    "error", "IDEMPOTENCY_KEY_REUSED",
                                    "message", "The idempotency key was used with a different request"
                            ))
                    )
            );

            case IN_PROGRESS -> Optional.of(
                    new PaymentOrchestrationResult(
                            409,
                            objectMapper.valueToTree(Map.of(
                                    "error", "PAYMENT_IN_PROGRESS",
                                    "message", "A request with this idempotency key is already in progress"
                            ))
                    )
            );
        };
    }

    private Optional<PaymentOrchestrationResult> handleRiskDecision(
            Payment payment,
            RiskAssessmentResult assessment,
            String idemKey
    ) {
        PaymentStatus targetStatus;
        int responseCode;
        String reason;

        if (assessment.decision() == RiskDecision.ALLOW) {
            return Optional.empty();
        }

        if (assessment.decision() == RiskDecision.REVIEW) {
            targetStatus = PaymentStatus.RISK_REVIEW;
            responseCode = 202;
            reason = "Payment requires manual risk review";
        } else {
            targetStatus = PaymentStatus.RISK_BLOCKED;
            responseCode = 422;
            reason = "Payment blocked by risk assessment";
        }

        var responseBody = objectMapper.valueToTree(Map.of(
                "paymentId", payment.getId(),
                "status", targetStatus,
                "riskScore", assessment.score(),
                "riskSignals", assessment.signals()
        ));

        Payment finalized = finalizationService.finalizePayment(
                payment.getId(),
                payment.getMerchantId(),
                idemKey,
                targetStatus,
                reason,
                "RISK_ENGINE",
                null,
                null,
                responseCode,
                responseBody
        );

        return Optional.of(
                new PaymentOrchestrationResult(
                        responseCode,
                        responseBody
                )
        );
    }

    private record PreparationOutcome(
            Payment payment,
            PaymentOrchestrationResult earlyResponse
    ) {
    }

    private PreparationOutcome prepareAndAssessPayment(
            UUID merchantId,
            String idemKey,
            long amountMinor,
            String currency,
            String orderRef
    ) {

        // 1. Check idempotency before creating a payment.
        Optional<PaymentOrchestrationResult> existingResponse =
                handleIdempotency(
                        merchantId,
                        idemKey,
                        amountMinor,
                        currency,
                        orderRef
                );

        if (existingResponse.isPresent()) {
            return new PreparationOutcome(
                    null,
                    existingResponse.get()
            );
        }

        // 2. Create and persist the payment.
        Payment payment = preparationService.preparePayment(
                merchantId,
                idemKey,
                amountMinor,
                currency,
                orderRef
        );

        // 3. Assess payment risk.
        RiskAssessmentResult assessment =
                riskAssessmentService.assess(payment);

        // 4. Finalize REVIEW or BLOCK decisions.
        Optional<PaymentOrchestrationResult> riskResponse =
                handleRiskDecision(
                        payment,
                        assessment,
                        idemKey
                );

        if (riskResponse.isPresent()) {
            return new PreparationOutcome(
                    null,
                    riskResponse.get()
            );
        }

        // 5. ALLOW: payment is ready for bank authorization.
        return new PreparationOutcome(payment, null);
    }

    public PaymentOrchestrationResult processPayment(
            UUID merchantId,
            String idemKey,
            long amountMinor,
            String currency,
            String orderRef
    ) {
        PreparationOutcome outcome = prepareAndAssessPayment(
                merchantId,
                idemKey,
                amountMinor,
                currency,
                orderRef
        );

        if (outcome.earlyResponse() != null) {
            return outcome.earlyResponse();
        }

        return authorizePayment(outcome.payment(), idemKey);
    }

    private PaymentOrchestrationResult authorizePayment(
            Payment payment,
            String idemKey
    ) {
        try {
            BankAuthorizeRequest request = new BankAuthorizeRequest(
                    "ledgerflow:" + payment.getId(),
                    payment.getMerchantId(),
                    payment.getAmountMinor(),
                    payment.getCurrency()
            );

            BankResponse bankResponse = bankClient.authorize(request);

            if (bankResponse == null) {
                return finalizeUnknown(
                        payment,
                        idemKey,
                        "Bank returned an empty authorization response"
                );
            }

            if (bankResponse.status() == BankTransactionStatus.DECLINED) {
                var body = objectMapper.valueToTree(Map.of(
                        "paymentId", payment.getId(),
                        "status", PaymentStatus.FAILED,
                        "message", "Bank declined the payment"
                ));

                finalizationService.finalizePayment(
                        payment.getId(),
                        payment.getMerchantId(),
                        idemKey,
                        PaymentStatus.FAILED,
                        "Bank declined authorization",
                        "BANK",
                        bankResponse.bankRef(),
                        "BANK_DECLINED",
                        422,
                        body
                );

                return new PaymentOrchestrationResult(422, body);
            }

            if (bankResponse.status() == BankTransactionStatus.APPROVED) {

                if (bankResponse.bankRef() == null
                        || bankResponse.bankRef().isBlank()) {
                    return finalizeUnknown(
                            payment,
                            idemKey,
                            "Bank approved authorization but returned no bank reference"
                    );
                }

                var body = objectMapper.valueToTree(Map.of(
                        "paymentId", payment.getId(),
                        "status", PaymentStatus.AUTHORIZED,
                        "bankRef", bankResponse.bankRef()
                ));

                finalizationService.recordProgress(
                        payment.getId(),
                        PaymentStatus.AUTHORIZED,
                        "Bank approved authorization",
                        "BANK",
                        bankResponse.bankRef(),
                        null
                );

                return capturePayment(payment, idemKey, bankResponse.bankRef());
            }

            return finalizeUnknown(
                    payment,
                    idemKey,
                    "Bank returned an unexpected authorization status"
            );

        } catch (CallNotPermittedException ex) {

            recoveryService.releaseUnsentAttempt(
                    payment.getMerchantId(),
                    idemKey,
                    payment.getId()
            );

            var body = objectMapper.valueToTree(Map.of(
                    "error", "BANK_CIRCUIT_OPEN",
                    "message", "Bank is temporarily unavailable; retry the payment"
            ));

            return new PaymentOrchestrationResult(503, body);

        } catch (BankTimeoutException | BankCommunicationException ex) {

            return finalizeUnknown(payment, idemKey, ex.getMessage());

        } catch (BankHttpException ex) {

            return finalizeUnknown(
                    payment,
                    idemKey,
                    "Bank returned HTTP " + ex.getStatusCode()
            );
        }
    }

    private PaymentOrchestrationResult finalizeUnknown(
            Payment payment,
            String idemKey,
            String reason
    ) {
        var body = objectMapper.valueToTree(Map.of(
                "paymentId", payment.getId(),
                "status", PaymentStatus.UNKNOWN,
                "message", reason
        ));

        finalizationService.finalizePayment(
                payment.getId(),
                payment.getMerchantId(),
                idemKey,
                PaymentStatus.UNKNOWN,
                reason,
                "BANK",
                null,
                "BANK_OUTCOME_UNKNOWN",
                202,
                body
        );

        return new PaymentOrchestrationResult(202, body);
    }

    private PaymentOrchestrationResult capturePayment(
            Payment payment,
            String idemKey,
            String bankRef
    ) {
        try {
            BankResponse response = bankClient.capture(bankRef);

            if (response == null) {
                return finalizeUnknown(
                        payment,
                        idemKey,
                        "Bank returned an empty capture response"
                );
            }

            // A declined capture does not mean the authorization is cancelled.
            if (response.status() == BankTransactionStatus.DECLINED) {
                var body = objectMapper.valueToTree(Map.of(
                        "paymentId", payment.getId(),
                        "status", PaymentStatus.AUTHORIZED,
                        "message", "Capture was declined; authorization requires follow-up"
                ));

                return new PaymentOrchestrationResult(202, body);
            }

            // Do not mark CAPTURED unless the response matches our payment.
            boolean validResponse =
                    response.status() == BankTransactionStatus.CAPTURED
                            && bankRef.equals(response.bankRef())
                            && response.amountMinor() == payment.getAmountMinor()
                            && payment.getCurrency().equals(response.currency());

            if (!validResponse) {
                return finalizeUnknown(
                        payment,
                        idemKey,
                        "Bank returned an invalid or unexpected capture response"
                );
            }

            var body = objectMapper.valueToTree(Map.of(
                    "paymentId", payment.getId(),
                    "status", PaymentStatus.CAPTURED,
                    "bankRef", bankRef
            ));

            finalizationService.finalizePayment(
                    payment.getId(),
                    payment.getMerchantId(),
                    idemKey,
                    PaymentStatus.CAPTURED,
                    "Bank successfully captured payment",
                    "BANK",
                    bankRef,
                    null,
                    200,
                    body
            );

            return new PaymentOrchestrationResult(200, body);

        } catch (CallNotPermittedException ex) {

            // Authorization already happened. Never delete this payment attempt.
            var body = objectMapper.valueToTree(Map.of(
                    "paymentId", payment.getId(),
                    "status", PaymentStatus.AUTHORIZED,
                    "message", "Bank circuit is open; capture requires follow-up"
            ));

            return new PaymentOrchestrationResult(503, body);

        } catch (BankHttpException ex) {

            // A 422 is a known capture rejection, not proof that authorization failed.
            if (ex.getStatusCode() == 422) {
                var body = objectMapper.valueToTree(Map.of(
                        "paymentId", payment.getId(),
                        "status", PaymentStatus.AUTHORIZED,
                        "message", "Bank declined capture; authorization requires follow-up"
                ));

                return new PaymentOrchestrationResult(202, body);
            }

            return finalizeUnknown(
                    payment,
                    idemKey,
                    "Capture outcome is uncertain; bank returned HTTP "
                            + ex.getStatusCode()
            );

        } catch (BankTimeoutException | BankCommunicationException ex) {

            return finalizeUnknown(payment, idemKey, ex.getMessage());
        }
    }

}