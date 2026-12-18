package com.ledgerflow.chaosbank.controller;

import com.ledgerflow.chaosbank.dto.AuthorizeRequest;
import com.ledgerflow.chaosbank.dto.BankResponse;
import com.ledgerflow.chaosbank.dto.ChaosMode;
import com.ledgerflow.chaosbank.service.ChaosConfigService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@RestController
@RequestMapping("/bank")
public class BankController {

    private final ConcurrentHashMap<String, BankResponse> transactionStore = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, BankResponse> idempotencyStore = new ConcurrentHashMap<>();
    private final ChaosConfigService chaosConfigService;

    public BankController(ChaosConfigService chaosConfigService) {
        this.chaosConfigService = chaosConfigService;
    }

    @Operation(summary = "Authorize a payment",
            description = "Processes a payment authorization request using an idempotency key.")
    @ApiResponses({
            @ApiResponse(responseCode = "200",
                    description = "Authorization processed",
                    content = @Content(schema = @Schema(implementation = BankResponse.class)))
    })
    @PostMapping("/authorize")
    public ResponseEntity<BankResponse> authorize(@RequestBody AuthorizeRequest request) {
        if (request.idempotencyKey() != null && !request.idempotencyKey().isBlank()) {
            BankResponse cached = idempotencyStore.get(request.idempotencyKey());
            if (cached != null) {
                return ResponseEntity.ok(cached);
            }
        }

        ChaosMode effectiveMode = chaosConfigService.rollEffectiveMode();
        applyDelayIfNeeded(effectiveMode);

        String status = (effectiveMode == ChaosMode.DECLINE) ? "DECLINED" : "APPROVED";
        String bankRef = "bnk_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);

        BankResponse response = new BankResponse(
                bankRef,
                status,
                request.amountMinor(),
                request.currency() != null ? request.currency() : "INR",
                Instant.now()
        );

        transactionStore.put(bankRef, response);
        if (request.idempotencyKey() != null && !request.idempotencyKey().isBlank()) {
            idempotencyStore.putIfAbsent(request.idempotencyKey(), response);
        }

        return ResponseEntity.ok(response);
    }

    @Operation(summary = "Capture an authorized payment",
            description = "Captures a previously authorized payment.")
    @ApiResponses({
            @ApiResponse(responseCode = "200",
                    description = "Capture processed",
                    content = @Content(schema = @Schema(implementation = BankResponse.class))),
            @ApiResponse(responseCode = "404", description = "Transaction not found"),
            @ApiResponse(responseCode = "422", description = "Transaction was declined")
    })
    @PostMapping("/capture")
    public ResponseEntity<BankResponse> capture(@RequestParam String bankRef) {
        BankResponse existing = transactionStore.get(bankRef);
        if (existing == null) {
            return ResponseEntity.notFound().build();
        }
        if ("DECLINED".equals(existing.status())) {
            return ResponseEntity.status(422).body(existing);
        }

        ChaosMode effectiveMode = chaosConfigService.rollEffectiveMode();
        applyDelayIfNeeded(effectiveMode);

        BankResponse captured = new BankResponse(
                existing.bankRef(),
                "CAPTURED",
                existing.amountMinor(),
                existing.currency(),
                Instant.now()
        );

        transactionStore.put(bankRef, captured);
        return ResponseEntity.ok(captured);
    }

    @Operation(summary = "Get transaction status",
            description = "Retrieves the current status of a bank transaction.")
    @ApiResponses({
            @ApiResponse(responseCode = "200",
                    description = "Current transaction status",
                    content = @Content(schema = @Schema(implementation = BankResponse.class))),
            @ApiResponse(responseCode = "404", description = "Transaction not found")
    })
    @GetMapping("/transactions/{bankRef}")
    public ResponseEntity<BankResponse> getTransaction(@PathVariable String bankRef) {
        BankResponse existing = transactionStore.get(bankRef);
        if (existing == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(existing);
    }

    private void applyDelayIfNeeded(ChaosMode mode) {
        try {
            if (mode == ChaosMode.TIMEOUT) {
                Thread.sleep(chaosConfigService.getConfig().delayMs());
            } else if (mode == ChaosMode.SLOW) {
                Thread.sleep(Math.min(1000L, chaosConfigService.getConfig().delayMs()));
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}