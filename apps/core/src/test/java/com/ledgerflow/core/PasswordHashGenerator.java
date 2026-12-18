
package com.ledgerflow.core;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

public class PasswordHashGenerator {

    public static void main(String[] args) {

        String password = "Merchant@123";

        String hash = new BCryptPasswordEncoder().encode(password);

        System.out.println("BCrypt Hash: " + hash);
    }
}
