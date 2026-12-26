
package com.ledgerflow.core.payment.bank;

import com.ledgerflow.core.payment.bank.dto.BankAuthorizeRequest;

import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;

import org.junit.jupiter.api.Test;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.net.SocketTimeoutException;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;

@SpringBootTest
@Import(BankCircuitBreakerSpringTest.BankTestConfig.class)
class BankCircuitBreakerSpringTest {

    @Autowired
    private BankClient bankClient;

    @Autowired
    private BankTestResources resources;

    @Autowired
    private CircuitBreakerRegistry registry;

    @Test
    void shouldOpenSpringManagedBankCircuitAfterRepeatedTimeouts() {

        // Verify Spring created an AOP proxy for BankClient
        assertTrue(AopUtils.isAopProxy(bankClient));

        CircuitBreaker circuitBreaker = registry.circuitBreaker("bank");

        assertEquals(
                CircuitBreaker.State.CLOSED,
                circuitBreaker.getState()
        );

        // Prepare 10 simulated bank timeouts
        for (int i = 0; i < 10; i++) {
            resources.server().expect(
                    requestTo("http://localhost:8081/bank/authorize")
            ).andRespond(
                    withException(new SocketTimeoutException("Bank timed out"))
            );
        }

        // Send 10 requests through the actual Spring-managed BankClient
        for (int i = 0; i < 10; i++) {

            String requestKey = "ledgerflow-payment-" + i;

            assertThrows(
                    BankTimeoutException.class,
                    () -> bankClient.authorize(
                            new BankAuthorizeRequest(
                                    requestKey,
                                    UUID.randomUUID(),
                                    50000,
                                    "INR"
                            )
                    )
            );
        }

        // The configured threshold should open the circuit
        assertEquals(
                CircuitBreaker.State.OPEN,
                circuitBreaker.getState()
        );

        // An additional request must be rejected by the circuit
        assertThrows(
                CallNotPermittedException.class,
                () -> bankClient.authorize(
                        new BankAuthorizeRequest(
                                "ledgerflow-payment-extra",
                                UUID.randomUUID(),
                                50000,
                                "INR"
                        )
                )
        );

        // Verify exactly 10 HTTP requests reached the mock bank
        resources.server().verify();
    }

    record BankTestResources(
            RestClient restClient,
            MockRestServiceServer server
    ) {}

    @TestConfiguration
    static class BankTestConfig {

        @Bean
        BankTestResources bankTestResources() {

            RestClient.Builder builder = RestClient.builder()
                    .baseUrl("http://localhost:8081");

            MockRestServiceServer server =
                    MockRestServiceServer.bindTo(builder).build();

            return new BankTestResources(builder.build(), server);
        }

        @Bean
        @Primary
        RestClient testBankRestClient(BankTestResources resources) {
            return resources.restClient();
        }
    }
}
