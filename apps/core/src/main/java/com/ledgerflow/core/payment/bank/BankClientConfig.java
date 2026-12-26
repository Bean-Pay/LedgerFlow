package com.ledgerflow.core.payment.bank;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class BankClientConfig {

    @Bean
    public RestClient bankRestClient(
            RestClient.Builder builder,
            @Value("${ledgerflow.bank.base-url}") String baseUrl,
            @Value("${ledgerflow.bank.connect-timeout}") Duration connectTimeout,
            @Value("${ledgerflow.bank.read-timeout}") Duration readTimeout
    ) {
        SimpleClientHttpRequestFactory requestFactory =
                new SimpleClientHttpRequestFactory();

        requestFactory.setConnectTimeout(connectTimeout);
        requestFactory.setReadTimeout(readTimeout);

        return builder
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .build();
    }
}