package com.ledgerflow.core.payment.bank;

public class BankHttpException extends RuntimeException {

    private final int statusCode;
    private final String responseBody;

    public BankHttpException(
            String message,
            Throwable cause,
            int statusCode,
            String responseBody
    ) {
        super(message, cause);
        this.statusCode = statusCode;
        this.responseBody = responseBody;
    }

    public int getStatusCode() {
        return statusCode;
    }

    public String getResponseBody() {
        return responseBody;
    }
}