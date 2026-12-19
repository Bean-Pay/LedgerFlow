
package com.ledgerflow.core.apikey;

import com.ledgerflow.core.merchant.Merchant;
import com.ledgerflow.core.merchant.MerchantRepository;
import com.ledgerflow.core.merchant.MerchantStatus;
import com.ledgerflow.core.merchant.User;
import com.ledgerflow.core.merchant.UserRepository;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/merchant/api-keys")
@PreAuthorize("hasRole('MERCHANT_USER')")
public class ApiKeyController {

    private final ApiKeyService apiKeyService;
    private final UserRepository userRepository;
    private final MerchantRepository merchantRepository;

    public ApiKeyController(
            ApiKeyService apiKeyService,
            UserRepository userRepository,
            MerchantRepository merchantRepository) {

        this.apiKeyService = apiKeyService;
        this.userRepository = userRepository;
        this.merchantRepository = merchantRepository;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiKeyResponse createApiKey(
            @Valid @RequestBody CreateApiKeyRequest request,
            Authentication authentication) {

        User user = userRepository.findByEmail(authentication.getName())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED, "User not found"
                ));

        if (user.getMerchantId() == null) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "User is not associated with a merchant"
            );
        }

        Merchant merchant = merchantRepository.findById(user.getMerchantId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Merchant not found"
                ));

        if (merchant.getStatus() != MerchantStatus.ACTIVE) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Merchant is not active"
            );
        }

        return apiKeyService.generateApiKey(
                merchant.getId(),
                request.mode()
        );
    }
}
