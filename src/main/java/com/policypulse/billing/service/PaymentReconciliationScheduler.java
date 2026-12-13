package com.policypulse.billing.service;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(
        name = "billing.reconciliation.enabled", havingValue = "true", matchIfMissing = true)
public class PaymentReconciliationScheduler {

    private final PaymentReconciliationService paymentReconciliationService;
    private final PaymentReconciliationLockService lockService;

    public PaymentReconciliationScheduler(
            PaymentReconciliationService paymentReconciliationService,
            PaymentReconciliationLockService lockService) {

        this.paymentReconciliationService =
                paymentReconciliationService;

        this.lockService =
                lockService;
    }

    @Scheduled(fixedDelayString = "${billing.reconciliation.interval}")
    public void reconcilePayments() {

        Optional<String> lockToken =
                lockService.tryAcquire();

        if (lockToken.isEmpty()) {
            return;
        }

        try {

            paymentReconciliationService
                    .reconcileStalePendingPayments();

        } finally {

            lockService.release(
                    lockToken.get()
            );
        }
    }
}
