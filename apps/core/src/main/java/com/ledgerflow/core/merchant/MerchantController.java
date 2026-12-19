
package com.ledgerflow.core.merchant;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/admin/merchants")
@PreAuthorize("hasRole('PLATFORM_ADMIN')")
public class MerchantController {

    private final MerchantService merchantService;

    public MerchantController(MerchantService merchantService) {
        this.merchantService = merchantService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public MerchantResponse createMerchant(
            @Valid @RequestBody CreateMerchantRequest request) {

        Merchant merchant = merchantService.createMerchant(
                request.name(),
                request.email(),
                request.feeBps(),
                request.settlementCutoff()
        );

        return MerchantResponse.from(merchant);
    }

    @GetMapping
    public List<MerchantResponse> getAllMerchants() {

        return merchantService.getAllMerchants()
                .stream()
                .map(MerchantResponse::from)
                .toList();
    }
}
