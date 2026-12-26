package com.ledgerflow.core.payment.bank;

import com.ledgerflow.core.payment.bank.dto.BankAuthorizeRequest;
import com.ledgerflow.core.payment.bank.dto.BankResponse;

import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;

import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;
import java.util.function.Supplier;

@Component
public class BankClient {

    private final RestClient restClient;

    public BankClient(RestClient bankRestClient) {
        this.restClient = bankRestClient;
    }

    @CircuitBreaker(name = "bank")
    public BankResponse authorize(BankAuthorizeRequest request) {
        return executeBankRequest(() ->
                restClient.post()
                        .uri("/bank/authorize")
                        .body(request)
                        .retrieve()
                        .body(BankResponse.class)
        );
    }

    @CircuitBreaker(name = "bank")
    public BankResponse capture(String bankRef) {
        return executeBankRequest(() ->
                restClient.post()
                        .uri(uriBuilder -> uriBuilder
                                .path("/bank/capture")
                                .queryParam("bankRef", bankRef)
                                .build())
                        .retrieve()
                        .body(BankResponse.class)
        );
    }

    @CircuitBreaker(name = "bank")
    public BankResponse getTransaction(String bankRef) {
        return executeBankRequest(() ->
                restClient.get()
                        .uri("/bank/transactions/{bankRef}", bankRef)
                        .retrieve()
                        .body(BankResponse.class)
        );
    }

    private BankResponse executeBankRequest(
            Supplier<BankResponse> request
    ) {
        try {
            return request.get();

        } catch (ResourceAccessException ex) {

            if (isTimeout(ex)) {
                throw new BankTimeoutException(
                        "Timed out while communicating with Chaos Bank",
                        ex
                );
            }

            throw new BankCommunicationException(
                    "Could not communicate with Chaos Bank",
                    ex
            );

        } catch (RestClientResponseException ex) {

            throw new BankHttpException(
                    "Chaos Bank returned HTTP " + ex.getStatusCode().value(),
                    ex,
                    ex.getStatusCode().value(),
                    ex.getResponseBodyAsString()
            );
        }
    }

    private boolean isTimeout(Throwable exception) {

        Throwable current = exception;

        while (current != null) {

            if (current instanceof SocketTimeoutException
                    || current instanceof HttpTimeoutException) {
                return true;
            }

            current = current.getCause();
        }

        return false;
    }
}