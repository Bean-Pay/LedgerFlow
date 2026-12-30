
package com.ledgerflow.core.payment;

import com.fasterxml.jackson.databind.JsonNode;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;

import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.UUID;

@RestController
@RequestMapping("/api/payments")
@Validated
public class PaymentController {

    private final PaymentOrchestrationService orchestrationService;
    private final PaymentQueryService paymentQueryService;

    public PaymentController(
            PaymentOrchestrationService orchestrationService,
            PaymentQueryService paymentQueryService
    ) {
        this.orchestrationService = orchestrationService;
        this.paymentQueryService = paymentQueryService;
    }

    // Create a new payment
    @PostMapping(
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    public ResponseEntity<JsonNode> createPayment(
            @Valid @RequestBody CreatePaymentRequest request,
            @RequestHeader("Idempotency-Key")
            @NotBlank
            @Size(max = 255) String idempotencyKey,
            Authentication authentication
    ) {

        UUID merchantId = extractMerchantId(authentication);

        PaymentOrchestrationResult result =
                orchestrationService.processPayment(
                        merchantId,
                        idempotencyKey,
                        request.amountMinor(),
                        request.currency(),
                        request.orderRef()
                );

        return ResponseEntity
                .status(result.responseCode())
                .body(result.responseBody());
    }

    // List payments with optional filters and pagination
    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<PaymentPageResponse> listPayments(

            @RequestParam(defaultValue = "0")
            @Min(0)
            int page,

            @RequestParam(defaultValue = "20")
            @Min(1)
            @Max(100)
            int size,

            @RequestParam(required = false)
            PaymentStatus status,

            @RequestParam(required = false)
            Instant from,

            @RequestParam(required = false)
            Instant to,

            Authentication authentication
    ) {

        UUID merchantId = extractMerchantId(authentication);

        if (from != null && to != null && !from.isBefore(to)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "From date must be before to date"
            );
        }

        PaymentPageResponse response =
                paymentQueryService.listPayments(
                        merchantId,
                        status,
                        from,
                        to,
                        PageRequest.of(page, size)
                );

        return ResponseEntity.ok(response);
    }

    // Get one payment with its event history
    @GetMapping(
            value = "/{paymentId}",
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    public ResponseEntity<PaymentDetailsResponse> getPayment(
            @PathVariable UUID paymentId,
            Authentication authentication
    ) {

        UUID merchantId = extractMerchantId(authentication);

        PaymentDetailsResponse response =
                paymentQueryService.getPayment(paymentId, merchantId)
                        .orElseThrow(() -> new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Payment not found"
                        ));

        return ResponseEntity.ok(response);
    }

    // Extract merchant ID from authenticated API key
    private UUID extractMerchantId(Authentication authentication) {

        if (authentication == null ||
                !(authentication.getPrincipal() instanceof UUID merchantId)) {

            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Invalid merchant authentication"
            );
        }

        return merchantId;
    }
}
