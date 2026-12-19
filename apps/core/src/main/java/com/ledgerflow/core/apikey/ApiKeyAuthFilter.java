
package com.ledgerflow.core.apikey;

import com.ledgerflow.core.merchant.Merchant;
import com.ledgerflow.core.merchant.MerchantRepository;
import com.ledgerflow.core.merchant.MerchantStatus;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.io.IOException;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Collections;

@Component
public class ApiKeyAuthFilter extends OncePerRequestFilter {

    private final ApiKeyRepository apiKeyRepository;
    private final MerchantRepository merchantRepository;

    public ApiKeyAuthFilter(
            ApiKeyRepository apiKeyRepository,
            MerchantRepository merchantRepository) {
        this.apiKeyRepository = apiKeyRepository;
        this.merchantRepository = merchantRepository;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getServletPath().startsWith("/api/");
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {

        String rawKey = request.getHeader("X-API-Key");

        if (rawKey == null || rawKey.isBlank()) {
            filterChain.doFilter(request, response);
            return;
        }

        String keyHash = hashApiKey(rawKey);

        ApiKey apiKey = apiKeyRepository.findByKeyHash(keyHash)
                .orElse(null);

        if (apiKey == null || apiKey.getStatus() != ApiKeyStatus.ACTIVE) {
            response.sendError(401, "Invalid or revoked API key");
            return;
        }

        Merchant merchant = merchantRepository.findById(apiKey.getMerchantId())
                .orElse(null);

        if (merchant == null || merchant.getStatus() != MerchantStatus.ACTIVE) {
            response.sendError(401, "Merchant is not active");
            return;
        }

        UsernamePasswordAuthenticationToken authentication =
                new UsernamePasswordAuthenticationToken(
                        apiKey.getMerchantId(),
                        null,
                        Collections.singletonList(
                                new SimpleGrantedAuthority("MERCHANT_API")
                        )
                );

        SecurityContextHolder.getContext().setAuthentication(authentication);

        apiKey.setLastUsedAt(Instant.now());
        apiKeyRepository.save(apiKey);

        filterChain.doFilter(request, response);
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
