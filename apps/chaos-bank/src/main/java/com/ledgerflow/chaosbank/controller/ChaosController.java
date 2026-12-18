package com.ledgerflow.chaosbank.controller;

import com.ledgerflow.chaosbank.dto.ChaosConfig;
import com.ledgerflow.chaosbank.service.ChaosConfigService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;

@RestController
@RequestMapping("/chaos")
public class ChaosController {

    private final ChaosConfigService chaosConfigService;

    public ChaosController(ChaosConfigService chaosConfigService) {
        this.chaosConfigService = chaosConfigService;
    }

    @Operation(summary = "Get chaos configuration",
            description = "Retrieves the current simulated bank failure configuration.")
    @ApiResponse(responseCode = "200",
            description = "Current chaos configuration",
            content = @Content(schema = @Schema(implementation = ChaosConfig.class)))
    @GetMapping("/config")
    public ResponseEntity<ChaosConfig> getConfig() {
        return ResponseEntity.ok(chaosConfigService.getConfig());
    }

    @Operation(summary = "Update chaos configuration",
            description = "Updates the simulated bank failure mode and probability.")
    @ApiResponse(responseCode = "200",
            description = "Updated chaos configuration",
            content = @Content(schema = @Schema(implementation = ChaosConfig.class)))
    @PostMapping("/config")
    public ResponseEntity<ChaosConfig> updateConfig(@RequestBody ChaosConfig config) {
        return ResponseEntity.ok(chaosConfigService.updateConfig(config));
    }
}