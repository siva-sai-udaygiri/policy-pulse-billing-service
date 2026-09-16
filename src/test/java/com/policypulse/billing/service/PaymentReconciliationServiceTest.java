package com.policypulse.billing.service;

import com.policypulse.billing.domain.PaymentStatus;
import com.policypulse.billing.domain.PremiumPayment;
import com.policypulse.billing.gateway.PaymentGatewayClient;
import com.policypulse.billing.gateway.PaymentGatewayOutcome;
import com.policypulse.billing.gateway.PaymentGatewayResult;
import com.policypulse.billing.repository.PremiumPaymentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentReconciliationServiceTest {

    @Mock
    private PremiumPaymentRepository premiumPaymentRepository;

    @Mock
    private PaymentGatewayClient paymentGatewayClient;

    @Mock
    private PremiumPaymentService premiumPaymentService;

    private PaymentReconciliationService reconciliationService;

    @BeforeEach
    void setUp() {

        reconciliationService =
                new PaymentReconciliationService(
                        premiumPaymentRepository,
                        paymentGatewayClient,
                        premiumPaymentService,
                        Duration.ofMinutes(10)
                );
    }

    @Test
    void shouldMarkPaymentSuccessfulWhenGatewayReturnsSuccess() {

        PremiumPayment payment = new PremiumPayment();

        ReflectionTestUtils.setField(
                payment,
                "id",
                1L
        );

        payment.setStatus(PaymentStatus.PENDING.name());
        payment.setGatewayTransactionId("pi_123");

        when(
                premiumPaymentRepository
                        .findByStatusAndUpdatedAtBeforeAndGatewayTransactionIdIsNotNull(
                                eq(PaymentStatus.PENDING.name()),
                                any(OffsetDateTime.class)
                        )
        ).thenReturn(List.of(payment));

        when(paymentGatewayClient.getPaymentStatus("pi_123"))
                .thenReturn(
                        new PaymentGatewayResult(
                                PaymentGatewayOutcome.SUCCESS,
                                "pi_123",
                                null
                        )
                );

        reconciliationService.reconcileStalePendingPayments();

        verify(paymentGatewayClient)
                .getPaymentStatus("pi_123");

        verify(premiumPaymentService)
                .handleGatewaySuccess(
                        1L,
                        "pi_123"
                );

        verify(premiumPaymentService, never())
                .handleGatewayFailure(
                        any(),
                        any()
                );
    }

    @Test
    void shouldMarkPaymentFailedWhenGatewayReturnsFailed() {

        PremiumPayment payment = new PremiumPayment();

        ReflectionTestUtils.setField(
                payment,
                "id",
                2L
        );

        payment.setStatus(PaymentStatus.PENDING.name());
        payment.setGatewayTransactionId("pi_456");

        when(
                premiumPaymentRepository
                        .findByStatusAndUpdatedAtBeforeAndGatewayTransactionIdIsNotNull(
                                eq(PaymentStatus.PENDING.name()),
                                any(OffsetDateTime.class)
                        )
        ).thenReturn(List.of(payment));

        when(paymentGatewayClient.getPaymentStatus("pi_456"))
                .thenReturn(
                        new PaymentGatewayResult(
                                PaymentGatewayOutcome.FAILED,
                                "pi_456",
                                "Card declined"
                        )
                );

        reconciliationService.reconcileStalePendingPayments();

        verify(paymentGatewayClient)
                .getPaymentStatus("pi_456");

        verify(premiumPaymentService)
                .handleGatewayFailure(
                        2L,
                        "Card declined"
                );

        verify(premiumPaymentService, never())
                .handleGatewaySuccess(
                        any(),
                        any()
                );
    }

    @Test
    void shouldLeavePaymentPendingWhenGatewayReturnsPending() {

        PremiumPayment payment = new PremiumPayment();

        ReflectionTestUtils.setField(
                payment,
                "id",
                3L
        );

        payment.setStatus(PaymentStatus.PENDING.name());
        payment.setGatewayTransactionId("pi_789");

        when(
                premiumPaymentRepository
                        .findByStatusAndUpdatedAtBeforeAndGatewayTransactionIdIsNotNull(
                                eq(PaymentStatus.PENDING.name()),
                                any(OffsetDateTime.class)
                        )
        ).thenReturn(List.of(payment));

        when(paymentGatewayClient.getPaymentStatus("pi_789"))
                .thenReturn(
                        new PaymentGatewayResult(
                                PaymentGatewayOutcome.PENDING,
                                "pi_789",
                                null
                        )
                );

        reconciliationService.reconcileStalePendingPayments();

        verify(paymentGatewayClient)
                .getPaymentStatus("pi_789");

        verify(premiumPaymentService, never())
                .handleGatewaySuccess(
                        any(),
                        any()
                );

        verify(premiumPaymentService, never())
                .handleGatewayFailure(
                        any(),
                        any()
                );
    }
}