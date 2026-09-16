package com.policypulse.billing.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;

public record CreatePremiumPaymentRequest(

        @NotNull
        Long policyId,

        @NotNull
        @DecimalMin("0.01")
        BigDecimal amount,

        @NotNull
        @FutureOrPresent
        LocalDate dueDate
) {
}