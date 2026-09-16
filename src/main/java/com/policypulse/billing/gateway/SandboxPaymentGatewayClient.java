package com.policypulse.billing.gateway;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.UUID;

@ConditionalOnProperty(
        name = "billing.gateway.provider",
        havingValue = "sandbox",
        matchIfMissing = true
)
@Component
public class SandboxPaymentGatewayClient implements PaymentGatewayClient {

    private final String outcome;

    public SandboxPaymentGatewayClient(
            @Value("${billing.gateway.sandbox.outcome:SUCCESS}") String outcome) {
        this.outcome = outcome;
    }

    @Override
    public PaymentGatewayResult charge(
            Long paymentId,
            BigDecimal amount,
            String idempotencyKey,
            String paymentMethodId) {

        if ("FAILURE".equalsIgnoreCase(outcome)) {
            return new PaymentGatewayResult(
                    PaymentGatewayOutcome.FAILED,
                    null,
                    "Sandbox payment declined"
            );
        }
        return new PaymentGatewayResult(
                PaymentGatewayOutcome.SUCCESS,
                UUID.randomUUID().toString(),
                null
        );
    }
    @Override
    public PaymentGatewayResult getPaymentStatus(
            String transactionId) {

        return new PaymentGatewayResult(
                PaymentGatewayOutcome.SUCCESS,
                transactionId,
                null
        );
    }
}