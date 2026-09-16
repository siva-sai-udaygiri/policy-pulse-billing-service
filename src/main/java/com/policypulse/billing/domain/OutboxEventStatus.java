package com.policypulse.billing.domain;

public enum OutboxEventStatus {
    PENDING,
    PUBLISHED,
    FAILED
}