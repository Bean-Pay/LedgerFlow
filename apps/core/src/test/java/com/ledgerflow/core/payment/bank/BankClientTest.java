package com.ledgerflow.core.payment.bank;

import com.ledgerflow.core.payment.bank.dto.BankAuthorizeRequest;
import com.ledgerflow.core.payment.bank.dto.BankResponse;
import com.ledgerflow.core.payment.bank.dto.BankTransactionStatus;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.net.SocketTimeoutException;
import java.io.IOException;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class BankClientTest {

    private MockRestServiceServer mockServer;
    private BankClient bankClient;

    @BeforeEach
    void setUp() {

        RestClient.Builder builder = RestClient.builder()
                .baseUrl("http://localhost:8081");

        mockServer = MockRestServiceServer.bindTo(builder).build();

        bankClient = new BankClient(builder.build());
    }

    @Test
    void shouldAuthorizePaymentSuccessfully() {

        mockServer.expect(requestTo("http://localhost:8081/bank/authorize"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("""
                        {
                          "bankRef": "bnk_123",
                          "status": "APPROVED",
                          "amountMinor": 50000,
                          "currency": "INR",
                          "timestamp": "2026-12-26T10:30:00Z"
                        }
                        """, MediaType.APPLICATION_JSON));

        BankResponse response = bankClient.authorize(
                new BankAuthorizeRequest(
                        "ledgerflow-payment-123",
                        UUID.randomUUID(),
                        50000,
                        "INR"
                )
        );

        assertEquals("bnk_123", response.bankRef());
        assertEquals(BankTransactionStatus.APPROVED, response.status());

        mockServer.verify();
    }

    @Test
    void shouldCapturePaymentSuccessfully() {

        mockServer.expect(requestTo(
                        "http://localhost:8081/bank/capture?bankRef=bnk_123"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("""
                        {
                          "bankRef": "bnk_123",
                          "status": "CAPTURED",
                          "amountMinor": 50000,
                          "currency": "INR",
                          "timestamp": "2026-12-26T10:31:00Z"
                        }
                        """, MediaType.APPLICATION_JSON));

        BankResponse response = bankClient.capture("bnk_123");

        assertEquals(BankTransactionStatus.CAPTURED, response.status());

        mockServer.verify();
    }

    @Test
    void shouldGetTransactionSuccessfully() {

        mockServer.expect(requestTo(
                        "http://localhost:8081/bank/transactions/bnk_123"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        {
                          "bankRef": "bnk_123",
                          "status": "APPROVED",
                          "amountMinor": 50000,
                          "currency": "INR",
                          "timestamp": "2026-12-26T10:30:00Z"
                        }
                        """, MediaType.APPLICATION_JSON));

        BankResponse response = bankClient.getTransaction("bnk_123");

        assertEquals("bnk_123", response.bankRef());

        mockServer.verify();
    }

    @Test
    void shouldPreserveHttpErrorDetails() {

        mockServer.expect(requestTo(
                        "http://localhost:8081/bank/capture?bankRef=bnk_123"))
                .andRespond(withStatus(
                        org.springframework.http.HttpStatus.UNPROCESSABLE_ENTITY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("""
                                {"message":"Transaction declined"}
                                """));

        BankHttpException exception = assertThrows(
                BankHttpException.class,
                () -> bankClient.capture("bnk_123")
        );

        assertEquals(422, exception.getStatusCode());
        assertTrue(exception.getResponseBody().contains("declined"));

        mockServer.verify();
    }

    @Test
    void shouldRecognizeReadTimeout() {

        mockServer.expect(requestTo(
                        "http://localhost:8081/bank/authorize"))
                .andRespond(withException(
                        new SocketTimeoutException("Read timed out")
                ));

        assertThrows(
                BankTimeoutException.class,
                () -> bankClient.authorize(
                        new BankAuthorizeRequest(
                                "ledgerflow-payment-123",
                                UUID.randomUUID(),
                                50000,
                                "INR"
                        )
                )
        );

        mockServer.verify();
    }

    @Test
    void shouldRecognizeConnectionFailure() {

        mockServer.expect(requestTo(
                        "http://localhost:8081/bank/authorize"))
                .andRespond(withException(
                        new IOException("Connection refused")
                ));

        assertThrows(
                BankCommunicationException.class,
                () -> bankClient.authorize(
                        new BankAuthorizeRequest(
                                "ledgerflow-payment-123",
                                UUID.randomUUID(),
                                50000,
                                "INR"
                        )
                )
        );

        mockServer.verify();
    }
}