package com.ledgerflow.core.payment;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.server.ResponseStatusException;
import java.util.Optional;
import java.util.List;
import java.time.Instant;


import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentControllerTest {

    @Mock
    private PaymentOrchestrationService orchestrationService;

    @InjectMocks
    private PaymentController paymentController;

    @Mock
    private PaymentQueryService paymentQueryService;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void shouldCreatePaymentUsingAuthenticatedMerchantId() {
        UUID merchantId = UUID.randomUUID();
        String idempotencyKey = "test-idem-001";

        CreatePaymentRequest request =
                new CreatePaymentRequest(50000L, "INR", "ORDER-001");

        Authentication authentication =
                new UsernamePasswordAuthenticationToken(
                        merchantId, null, java.util.List.of()
                );

        JsonNode responseBody = objectMapper.createObjectNode()
                .put("paymentId", "payment-001")
                .put("status", "CAPTURED");

        when(orchestrationService.processPayment(
                merchantId, idempotencyKey, 50000L, "INR", "ORDER-001"
        )).thenReturn(new PaymentOrchestrationResult(
                HttpStatus.CREATED.value(), responseBody
        ));

        ResponseEntity<JsonNode> response =
                paymentController.createPayment(
                        request, idempotencyKey, authentication
                );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(response.getBody()).isEqualTo(responseBody);

        verify(orchestrationService).processPayment(
                merchantId, idempotencyKey, 50000L, "INR", "ORDER-001"
        );
    }

    @Test
    void shouldRejectAuthenticationWithNonUuidPrincipal() {
        Authentication authentication =
                new UsernamePasswordAuthenticationToken(
                        "some-user", null, java.util.List.of()
                );

        CreatePaymentRequest request =
                new CreatePaymentRequest(50000L, "INR", "ORDER-002");

        assertThatThrownBy(() ->
                paymentController.createPayment(
                        request, "test-idem-002", authentication
                )
        ).isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Invalid merchant authentication");

        verifyNoInteractions(orchestrationService);
    }

    @Test
    void shouldReturnPaymentDetailsForAuthenticatedMerchant() {

        UUID merchantId = UUID.randomUUID();
        UUID paymentId = UUID.randomUUID();

        Authentication authentication =
                new UsernamePasswordAuthenticationToken(
                        merchantId, null, List.of()
                );

        PaymentDetailsResponse paymentResponse =
                new PaymentDetailsResponse(
                        paymentId,
                        50000L,
                        "INR",
                        PaymentStatus.CAPTURED,
                        "ORDER-001",
                        "BANK-001",
                        null,
                        null,
                        null,
                        List.of()
                );

        when(paymentQueryService.getPayment(paymentId, merchantId))
                .thenReturn(Optional.of(paymentResponse));

        ResponseEntity<PaymentDetailsResponse> response =
                paymentController.getPayment(paymentId, authentication);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isEqualTo(paymentResponse);

        verify(paymentQueryService).getPayment(paymentId, merchantId);
    }

    @Test
    void shouldReturnNotFoundWhenPaymentDoesNotBelongToMerchant() {

        UUID merchantId = UUID.randomUUID();
        UUID paymentId = UUID.randomUUID();

        Authentication authentication =
                new UsernamePasswordAuthenticationToken(
                        merchantId, null, List.of()
                );

        when(paymentQueryService.getPayment(paymentId, merchantId))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() ->
                paymentController.getPayment(paymentId, authentication)
        ).isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Payment not found");

        verify(paymentQueryService).getPayment(paymentId, merchantId);
    }

    @Test
    void shouldRejectGetPaymentWithInvalidAuthentication() {

        UUID paymentId = UUID.randomUUID();

        Authentication authentication =
                new UsernamePasswordAuthenticationToken(
                        "invalid-user", null, List.of()
                );

        assertThatThrownBy(() ->
                paymentController.getPayment(paymentId, authentication)
        ).isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Invalid merchant authentication");

        verifyNoInteractions(paymentQueryService);
    }


    @Test
    void shouldListPaymentsForAuthenticatedMerchant() {

        UUID merchantId = UUID.randomUUID();

        Authentication authentication =
                new UsernamePasswordAuthenticationToken(
                        merchantId, null, List.of()
                );

        PaymentPageResponse expectedResponse =
                new PaymentPageResponse(
                        List.of(),
                        0,
                        20,
                        0,
                        0,
                        true
                );

        when(paymentQueryService.listPayments(
                eq(merchantId),
                isNull(),
                isNull(),
                isNull(),
                any()
        )).thenReturn(expectedResponse);

        ResponseEntity<PaymentPageResponse> response =
                paymentController.listPayments(
                        0,
                        20,
                        null,
                        null,
                        null,
                        authentication
                );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isEqualTo(expectedResponse);

        verify(paymentQueryService).listPayments(
                eq(merchantId),
                isNull(),
                isNull(),
                isNull(),
                any()
        );
    }

    @Test
    void shouldListPaymentsWithFilters() {

        UUID merchantId = UUID.randomUUID();

        Authentication authentication =
                new UsernamePasswordAuthenticationToken(
                        merchantId, null, List.of()
                );

        Instant from = Instant.parse("2026-12-01T00:00:00Z");
        Instant to = Instant.parse("2026-12-02T00:00:00Z");

        PaymentPageResponse expectedResponse =
                new PaymentPageResponse(
                        List.of(),
                        0,
                        10,
                        0,
                        0,
                        true
                );

        when(paymentQueryService.listPayments(
                eq(merchantId),
                eq(PaymentStatus.CAPTURED),
                eq(from),
                eq(to),
                any()
        )).thenReturn(expectedResponse);

        ResponseEntity<PaymentPageResponse> response =
                paymentController.listPayments(
                        0,
                        10,
                        PaymentStatus.CAPTURED,
                        from,
                        to,
                        authentication
                );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isEqualTo(expectedResponse);

        verify(paymentQueryService).listPayments(
                eq(merchantId),
                eq(PaymentStatus.CAPTURED),
                eq(from),
                eq(to),
                any()
        );
    }

    @Test
    void shouldRejectInvalidDateRange() {

        UUID merchantId = UUID.randomUUID();

        Authentication authentication =
                new UsernamePasswordAuthenticationToken(
                        merchantId, null, List.of()
                );

        Instant from = Instant.parse("2026-12-02T00:00:00Z");
        Instant to = Instant.parse("2026-12-01T00:00:00Z");

        assertThatThrownBy(() ->
                paymentController.listPayments(
                        0,
                        20,
                        null,
                        from,
                        to,
                        authentication
                )
        ).isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("From date must be before to date");

        verifyNoInteractions(paymentQueryService);
    }

}