
package com.ledgerflow.core.security;

import com.ledgerflow.core.merchant.User;
import io.jsonwebtoken.ExpiredJwtException;
import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class JwtServiceTest {

    @Test
    void expiredTokenShouldBeRejected() {

        String secret = Base64.getEncoder().encodeToString(
                "01234567890123456789012345678901".getBytes()
        );

        JwtService jwtService = new JwtService(secret, -1000);

        User user = mock(User.class);

        when(user.getEmail()).thenReturn("admin@ledgerflow.com");
        when(user.getRole()).thenReturn("PLATFORM_ADMIN");
        when(user.getMerchantId()).thenReturn(null);

        String expiredToken = jwtService.generateAccessToken(user);

        assertThrows(
                ExpiredJwtException.class,
                () -> jwtService.extractUsername(expiredToken)
        );
    }
}
