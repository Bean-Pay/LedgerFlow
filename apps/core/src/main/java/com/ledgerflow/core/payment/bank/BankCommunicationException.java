package com.ledgerflow.core.payment.bank;

public class BankCommunicationException extends RuntimeException {

    public BankCommunicationException(String message, Throwable cause) {
        super(message, cause);
    }
}