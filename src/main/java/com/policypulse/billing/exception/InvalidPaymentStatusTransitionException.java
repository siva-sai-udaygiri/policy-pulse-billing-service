package com.policypulse.billing.exception;

public class InvalidPaymentStatusTransitionException extends RuntimeException {

    public InvalidPaymentStatusTransitionException(
            String currentStatus,
            String newStatus
    ) {
        super("Cannot change payment status from "
                + currentStatus + " to " + newStatus);
    }
}