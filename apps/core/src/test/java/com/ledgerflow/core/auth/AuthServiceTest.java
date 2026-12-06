
package com.ledgerflow.core.auth;

import com.ledgerflow.core.merchant.User;
import com.ledgerflow.core.merchant.UserRepository;
import com.ledgerflow.core.security.JwtService;

import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class AuthServiceTest {

    @Test
    void loginWithWrongPasswordShouldBeRejected() {

        AuthenticationManager authenticationManager =
                mock(AuthenticationManager.class);

        UserRepository userRepository = mock(UserRepository.class);

        JwtService jwtService = mock(JwtService.class);

        AuthService authService = new AuthService(
                authenticationManager,
                userRepository,
                jwtService
        );

        when(authenticationManager.authenticate(any(
                UsernamePasswordAuthenticationToken.class)))
                .thenThrow(new BadCredentialsException("Invalid credentials"));

        LoginRequest request = new LoginRequest(
                "admin@ledgerflow.com",
                "wrong123"
        );

        assertThrows(
                BadCredentialsException.class,
                () -> authService.login(request)
        );

        verifyNoInteractions(userRepository, jwtService);
    }
}
