
package com.ledgerflow.core;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

class PasswordHashGeneratorTest {

    @Test
    void generatePasswordHash() {
        String password = System.getenv("ADMIN_INITIAL_PASSWORD");

        if (password == null || password.isBlank()) {
            throw new IllegalStateException("Set ADMIN_INITIAL_PASSWORD first");
        }

        String hash = new BCryptPasswordEncoder().encode(password);

        System.out.println("Generated BCrypt hash: " + hash);
    }
}
