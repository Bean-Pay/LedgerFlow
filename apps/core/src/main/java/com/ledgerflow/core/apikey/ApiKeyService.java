
package com.ledgerflow.core.apikey;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.UUID;

@Service
public class ApiKeyService {

    private final ApiKeyRepository apiKeyRepository;
    private final SecureRandom secureRandom = new SecureRandom();

    public ApiKeyService(ApiKeyRepository apiKeyRepository) {
        this.apiKeyRepository = apiKeyRepository;
    }

    @Transactional
    public ApiKeyResponse generateApiKey(UUID merchantId, ApiKeyMode mode) {

        // Generate 32 cryptographically secure random bytes
        byte[] randomBytes = new byte[32];
        secureRandom.nextBytes(randomBytes);

        // Convert random bytes into a URL-safe string
        String randomPart = Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(randomBytes);

        // Build the raw API key
        String prefix = "lf_" + mode.name().toLowerCase() + "_";
        String rawKey = prefix + randomPart;

        // Generate SHA-256 hash
        String keyHash = hashApiKey(rawKey);

        // Store only the prefix and hash
        ApiKey apiKey = new ApiKey(
                merchantId,
                prefix,
                keyHash,
                mode
        );

        ApiKey savedApiKey = apiKeyRepository.save(apiKey);

        return new ApiKeyResponse(
                savedApiKey.getId(),
                rawKey,
                savedApiKey.getMode().name(),
                savedApiKey.getStatus().name(),
                "Store this API key securely. It will not be shown again."
        );
    }

    private String hashApiKey(String rawKey) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");

            byte[] hashBytes = digest.digest(
                    rawKey.getBytes(java.nio.charset.StandardCharsets.UTF_8)
            );

            return java.util.HexFormat.of().formatHex(hashBytes);

        } catch (Exception exception) {
            throw new IllegalStateException(
                    "Unable to hash API key", exception
            );
        }
    }
}
