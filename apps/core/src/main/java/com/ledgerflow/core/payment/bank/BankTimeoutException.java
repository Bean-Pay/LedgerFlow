package com.ledgerflow.core.payment.bank;

public class BankTimeoutException extends RuntimeException {

    public BankTimeoutException(String message, Throwable cause) {
        super(message, cause);
    }
}