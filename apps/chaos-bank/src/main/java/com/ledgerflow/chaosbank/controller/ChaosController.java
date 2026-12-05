package com.ledgerflow.chaosbank.controller;

import com.ledgerflow.chaosbank.dto.ChaosConfig;
import com.ledgerflow.chaosbank.service.ChaosConfigService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/chaos")
public class ChaosController {

    private final ChaosConfigService chaosConfigService;

    public ChaosController(ChaosConfigService chaosConfigService) {
        this.chaosConfigService = chaosConfigService;
    }

    @GetMapping("/config")
    public ResponseEntity<ChaosConfig> getConfig() {
        return ResponseEntity.ok(chaosConfigService.getConfig());
    }

    @PostMapping("/config")
    public ResponseEntity<ChaosConfig> updateConfig(@RequestBody ChaosConfig config) {
        return ResponseEntity.ok(chaosConfigService.updateConfig(config));
    }
}