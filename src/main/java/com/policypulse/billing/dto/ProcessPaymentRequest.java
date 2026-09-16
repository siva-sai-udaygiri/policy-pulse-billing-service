package com.policypulse.billing.dto;

import jakarta.validation.constraints.NotBlank;

public record ProcessPaymentRequest(
        @NotBlank String paymentMethodId
) {
}