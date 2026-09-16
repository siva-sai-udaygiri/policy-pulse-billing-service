package com.policypulse.billing.gateway;

import java.math.BigDecimal;

public interface PaymentGatewayClient {

        PaymentGatewayResult charge(
                Long paymentId,
                BigDecimal amount,
                String idempotencyKey,
                String paymentMethodId
        );
    PaymentGatewayResult getPaymentStatus(
            String transactionId
    );
    }