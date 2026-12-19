
package com.ledgerflow.core.apikey;

import com.ledgerflow.core.merchant.Merchant;
import com.ledgerflow.core.merchant.MerchantRepository;
import com.ledgerflow.core.merchant.MerchantStatus;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import com.ledgerflow.core.apikey.ApiKeyRepository;
import com.ledgerflow.core.merchant.MerchantRepository;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.LocalTime;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ApiKeyAuthFilterTest {

    private ApiKeyAuthFilter filter;
    private FilterChain filterChain;

    @MockitoBean
    private ApiKeyRepository apiKeyRepository;

    @MockitoBean
    private MerchantRepository merchantRepository;

    private final String rawKey = "lf_test_valid123";
    private final UUID merchantId = UUID.randomUUID();

    private MockHttpServletRequest createApiRequest() {
        MockHttpServletRequest request =
                new MockHttpServletRequest("GET", "/api/test");

        request.setServletPath("/api/test");

        return request;
    }

    @BeforeEach
    void setUp() {
        apiKeyRepository = mock(ApiKeyRepository.class);
        merchantRepository = mock(MerchantRepository.class);

        filter = new ApiKeyAuthFilter(
                apiKeyRepository,
                merchantRepository
        );

        filterChain = mock(FilterChain.class);

        SecurityContextHolder.clearContext();
    }

    @Test
    void missingApiKeyShouldContinueFilterChain() throws Exception {
        MockHttpServletRequest request = createApiRequest();
        MockHttpServletResponse response =
                new MockHttpServletResponse();

        filter.doFilter(request, response, filterChain);

        verify(filterChain).doFilter(request, response);
        verifyNoInteractions(apiKeyRepository);
    }

    @Test
    void invalidApiKeyShouldReturn401() throws Exception {
        MockHttpServletRequest request = createApiRequest();
        request.addHeader("X-API-Key", "invalid-key");

        MockHttpServletResponse response =
                new MockHttpServletResponse();

        when(apiKeyRepository.findByKeyHash(anyString()))
                .thenReturn(Optional.empty());

        filter.doFilter(request, response, filterChain);

        assertEquals(401, response.getStatus());
        verify(filterChain, never()).doFilter(request, response);
    }

    @Test
    void revokedApiKeyShouldReturn401() throws Exception {
        ApiKey apiKey = new ApiKey(
                merchantId, "lf_test_", "some-hash", ApiKeyMode.TEST
        );
        apiKey.setStatus(ApiKeyStatus.REVOKED);

        MockHttpServletRequest request = createApiRequest();
        request.addHeader("X-API-Key", rawKey);

        MockHttpServletResponse response =
                new MockHttpServletResponse();

        when(apiKeyRepository.findByKeyHash(anyString()))
                .thenReturn(Optional.of(apiKey));

        filter.doFilter(request, response, filterChain);

        assertEquals(401, response.getStatus());
        verifyNoInteractions(merchantRepository);
    }

    @Test
    void activeApiKeyShouldAuthenticateMerchant() throws Exception {
        ApiKey apiKey = new ApiKey(
                merchantId, "lf_test_", "some-hash", ApiKeyMode.TEST
        );

        Merchant merchant = new Merchant(
                "Test Merchant",
                "test@example.com",
                100,
                LocalTime.of(18, 0)
        );
        merchant.setStatus(MerchantStatus.ACTIVE);

        MockHttpServletRequest request = createApiRequest();
        request.addHeader("X-API-Key", rawKey);

        MockHttpServletResponse response =
                new MockHttpServletResponse();

        when(apiKeyRepository.findByKeyHash(anyString()))
                .thenReturn(Optional.of(apiKey));
        when(merchantRepository.findById(merchantId))
                .thenReturn(Optional.of(merchant));

        filter.doFilter(request, response, filterChain);

        assertEquals(merchantId,
                SecurityContextHolder.getContext()
                        .getAuthentication().getPrincipal());

        assertTrue(
                SecurityContextHolder.getContext()
                        .getAuthentication()
                        .getAuthorities()
                        .stream()
                        .anyMatch(a -> a.getAuthority().equals("MERCHANT_API"))
        );

        assertNotNull(apiKey.getLastUsedAt());

        verify(apiKeyRepository).save(apiKey);
        verify(filterChain).doFilter(request, response);
    }

    @Test
    void inactiveMerchantShouldReturn401() throws Exception {
        ApiKey apiKey = new ApiKey(
                merchantId, "lf_test_", "some-hash", ApiKeyMode.TEST
        );

        Merchant merchant = new Merchant(
                "Test Merchant",
                "test@example.com",
                100,
                LocalTime.of(18, 0)
        );

        merchant.setStatus(MerchantStatus.PENDING);

        MockHttpServletRequest request = createApiRequest();
        request.addHeader("X-API-Key", rawKey);

        MockHttpServletResponse response =
                new MockHttpServletResponse();

        when(apiKeyRepository.findByKeyHash(anyString()))
                .thenReturn(Optional.of(apiKey));
        when(merchantRepository.findById(merchantId))
                .thenReturn(Optional.of(merchant));

        filter.doFilter(request, response, filterChain);

        assertEquals(401, response.getStatus());
        verify(filterChain, never()).doFilter(request, response);
    }
}
