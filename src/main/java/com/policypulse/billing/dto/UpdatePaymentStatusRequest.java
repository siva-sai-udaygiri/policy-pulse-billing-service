package com.policypulse.billing.dto;

import com.policypulse.billing.domain.PaymentStatus;
import jakarta.validation.constraints.NotNull;

public record UpdatePaymentStatusRequest(

        @NotNull
        PaymentStatus status

) {
}