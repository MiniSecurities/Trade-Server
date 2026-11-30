package com.sangyunpark99.tradeserver.quote.client;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;

@Configuration
public class QuoteStreamConfig {

    @Bean
    public RestClient quoteStreamRestClient(RestClient.Builder builder, @Value("${broker.base-url}") String baseUrl) {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(1))
                .build();

        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);

        return builder
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .build();
    }

}
