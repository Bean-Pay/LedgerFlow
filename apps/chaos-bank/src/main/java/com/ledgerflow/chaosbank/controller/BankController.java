package com.ledgerflow.chaosbank.controller;

import com.ledgerflow.chaosbank.dto.AuthorizeRequest;
import com.ledgerflow.chaosbank.dto.BankResponse;
import com.ledgerflow.chaosbank.dto.ChaosMode;
import com.ledgerflow.chaosbank.service.ChaosConfigService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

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