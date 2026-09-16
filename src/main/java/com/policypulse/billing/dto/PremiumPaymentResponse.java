package com.policypulse.billing.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

public record PremiumPaymentResponse(
        Long id,
        Long policyId,
        BigDecimal amount,
        LocalDate dueDate,
        String status,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt,
        Long version,
        Integer retryCount,
        String gatewayTransactionId,
        String failureReason
) {
}