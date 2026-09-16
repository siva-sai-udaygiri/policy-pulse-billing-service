package com.policypulse.billing.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentReconciliationSchedulerTest {

    @Mock
    private PaymentReconciliationService paymentReconciliationService;

    @Mock
    private PaymentReconciliationLockService lockService;

    private PaymentReconciliationScheduler scheduler;

    @BeforeEach
    void setUp() {

        scheduler =
                new PaymentReconciliationScheduler(
                        paymentReconciliationService,
                        lockService
                );
    }

    @Test
    void shouldRunReconciliationWhenLockIsAcquired() {

        when(lockService.tryAcquire())
                .thenReturn(Optional.of("token-123"));

        scheduler.reconcilePayments();

        verify(paymentReconciliationService)
                .reconcileStalePendingPayments();

        verify(lockService)
                .release("token-123");
    }

    @Test
    void shouldSkipReconciliationWhenLockIsNotAcquired() {

        when(lockService.tryAcquire())
                .thenReturn(Optional.empty());

        scheduler.reconcilePayments();

        verify(paymentReconciliationService, never())
                .reconcileStalePendingPayments();

        verify(lockService, never())
                .release(anyString());
    }
}