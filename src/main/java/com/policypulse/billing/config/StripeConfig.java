package com.policypulse.billing.config;

import com.stripe.StripeClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Configuration
public class StripeConfig {

    @Bean
    public StripeClient stripeClient(
            @Value("${billing.gateway.stripe.secret-key}")
            String secretKey,

            @Value("${billing.gateway.stripe.connect-timeout}")
            Duration connectTimeout,

            @Value("${billing.gateway.stripe.read-timeout}")
            Duration readTimeout) {

        return StripeClient.builder()
                .setApiKey(secretKey)
                .setConnectTimeout(
                        Math.toIntExact(connectTimeout.toMillis())
                )
                .setReadTimeout(
                        Math.toIntExact(readTimeout.toMillis())
                )
                .build();
    }
}