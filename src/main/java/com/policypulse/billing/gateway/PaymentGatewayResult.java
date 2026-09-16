package com.policypulse.billing.gateway;

public record PaymentGatewayResult(
        PaymentGatewayOutcome outcome,
        String transactionId,
        String failureReason
) {
}