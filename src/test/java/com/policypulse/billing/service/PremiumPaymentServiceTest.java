package com.policypulse.billing.service;

import com.policypulse.billing.domain.PaymentStatus;
import com.policypulse.billing.domain.PremiumPayment;
import com.policypulse.billing.dto.CreatePremiumPaymentRequest;
import com.policypulse.billing.dto.PremiumPaymentResponse;
import com.policypulse.billing.dto.UpdatePaymentStatusRequest;
import com.policypulse.billing.exception.InvalidPaymentStatusTransitionException;
import com.policypulse.billing.gateway.PaymentGatewayClient;
import com.policypulse.billing.gateway.PaymentGatewayException;
import com.policypulse.billing.gateway.PaymentGatewayOutcome;
import com.policypulse.billing.gateway.PaymentGatewayResult;
import com.policypulse.billing.repository.PremiumPaymentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PremiumPaymentServiceTest {

    @Mock
    private PremiumPaymentRepository premiumPaymentRepository;

    @InjectMocks
    private PremiumPaymentService premiumPaymentService;

    @Mock
    private PaymentGatewayClient paymentGatewayClient;
    @Mock
    private OutboxEventService outboxEventService;

    @BeforeEach
    void setUp() {
        premiumPaymentService =
                new PremiumPaymentService(
                        premiumPaymentRepository,
                        paymentGatewayClient,
                        outboxEventService
                );
    }

    @Test
    void shouldRejectPaidToPendingTransition() {

        // Arrange
        PremiumPayment payment = new PremiumPayment();
        payment.setStatus("PAID");

        when(premiumPaymentRepository.findById(1L))
                .thenReturn(Optional.of(payment));

        UpdatePaymentStatusRequest request =
                new UpdatePaymentStatusRequest(PaymentStatus.PENDING);

        // Act + Assert
        assertThrows(
                InvalidPaymentStatusTransitionException.class,
                () -> premiumPaymentService.updatePaymentStatus(1L, request)
        );

        verify(premiumPaymentRepository, never()).save(payment);
    }

    @Test
    void shouldAllowPendingToPaidTransition() {

        // Arrange
        PremiumPayment payment = new PremiumPayment();
        payment.setStatus("PENDING");

        when(premiumPaymentRepository.findById(1L))
                .thenReturn(Optional.of(payment));

        when(premiumPaymentRepository.save(payment))
                .thenReturn(payment);

        UpdatePaymentStatusRequest request =
                new UpdatePaymentStatusRequest(PaymentStatus.PAID);

        // Act
        PremiumPaymentResponse response =
                premiumPaymentService.updatePaymentStatus(1L, request);

        // Assert
        assertEquals("PAID", response.status());

        verify(premiumPaymentRepository).save(payment);
    }

    @Test
    void shouldAllowFailedToPendingTransition() {

        // Arrange
        PremiumPayment payment = new PremiumPayment();
        payment.setStatus("FAILED");

        when(premiumPaymentRepository.findById(1L))
                .thenReturn(Optional.of(payment));

        when(premiumPaymentRepository.save(payment))
                .thenReturn(payment);

        UpdatePaymentStatusRequest request =
                new UpdatePaymentStatusRequest(PaymentStatus.PENDING);

        // Act
        PremiumPaymentResponse response =
                premiumPaymentService.updatePaymentStatus(1L, request);

        // Assert
        assertEquals("PENDING", response.status());

        verify(premiumPaymentRepository).save(payment);
    }

    @Test
    void shouldAllowPendingToFailedTransition() {

        PremiumPayment payment = new PremiumPayment();
        payment.setStatus("PENDING");

        when(premiumPaymentRepository.findById(1L))
                .thenReturn(Optional.of(payment));

        when(premiumPaymentRepository.save(payment))
                .thenReturn(payment);

        UpdatePaymentStatusRequest request =
                new UpdatePaymentStatusRequest(PaymentStatus.FAILED);

        PremiumPaymentResponse response =
                premiumPaymentService.updatePaymentStatus(1L, request);

        assertEquals("FAILED", response.status());

        verify(premiumPaymentRepository).save(payment);
    }

    @Test
    void shouldRetryFailedPayment() {

        // Arrange
        PremiumPayment payment = new PremiumPayment();
        payment.setStatus("FAILED");
        payment.setRetryCount(0);

        when(premiumPaymentRepository.findById(1L))
                .thenReturn(Optional.of(payment));

        when(premiumPaymentRepository.save(payment))
                .thenReturn(payment);

        // Act
        PremiumPaymentResponse response =
                premiumPaymentService.retryPayment(1L);

        // Assert
        assertEquals("PENDING", response.status());
        assertEquals(1, response.retryCount());

        verify(premiumPaymentRepository).save(payment);
    }

    @Test
    void shouldRejectRetryWhenPaymentIsPaid() {

        PremiumPayment payment = new PremiumPayment();
        payment.setStatus("PAID");
        payment.setRetryCount(0);

        when(premiumPaymentRepository.findById(1L))
                .thenReturn(Optional.of(payment));

        assertThrows(
                InvalidPaymentStatusTransitionException.class,
                () -> premiumPaymentService.retryPayment(1L)
        );

        verify(premiumPaymentRepository, never()).save(payment);
    }

    @Test
    void shouldReturnExistingPaymentForSameIdempotencyKey() {

        // Arrange
        PremiumPayment existingPayment = new PremiumPayment();
        existingPayment.setPolicyId(1L);
        existingPayment.setAmount(new BigDecimal("500.00"));
        existingPayment.setDueDate(LocalDate.of(2026, 9, 15));
        existingPayment.setStatus("PENDING");
        existingPayment.setRetryCount(0);
        existingPayment.setIdempotencyKey("payment-test-123");

        when(premiumPaymentRepository
                .findByIdempotencyKey("payment-test-123"))
                .thenReturn(Optional.of(existingPayment));

        CreatePremiumPaymentRequest request =
                new CreatePremiumPaymentRequest(
                        1L,
                        new BigDecimal("500.00"),
                        LocalDate.of(2026, 9, 15)
                );

        // Act
        PremiumPaymentResponse response =
                premiumPaymentService.createPayment(
                        "payment-test-123",
                        request
                );

        // Assert
        assertEquals("PENDING", response.status());

        verify(premiumPaymentRepository, never())
                .save(any(PremiumPayment.class));
    }

    @Test
    void shouldCreatePaymentForNewIdempotencyKey() {

        CreatePremiumPaymentRequest request =
                new CreatePremiumPaymentRequest(
                        1L,
                        new BigDecimal("500.00"),
                        LocalDate.of(2026, 9, 15)
                );

        when(premiumPaymentRepository
                .findByIdempotencyKey("new-payment-key"))
                .thenReturn(Optional.empty());

        when(premiumPaymentRepository.save(any(PremiumPayment.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        PremiumPaymentResponse response =
                premiumPaymentService.createPayment(
                        "new-payment-key",
                        request
                );

        assertEquals("PENDING", response.status());
        assertEquals(0, response.retryCount());

        verify(premiumPaymentRepository)
                .save(any(PremiumPayment.class));
    }

    @Test
    void shouldRejectProcessingPaidPayment() {

        PremiumPayment payment = new PremiumPayment();
        payment.setStatus("PAID");

        when(premiumPaymentRepository.findById(1L))
                .thenReturn(Optional.of(payment));

        assertThrows(
                InvalidPaymentStatusTransitionException.class,
                () -> premiumPaymentService.processPayment(1L, "pm_test_123")
        );

        verify(paymentGatewayClient, never())
                .charge(any(), any(), any(), any());

        verify(premiumPaymentRepository, never())
                .save(any(PremiumPayment.class));
    }

    @Test
    void shouldProcessPendingPaymentSuccessfully() {

        PremiumPayment payment = new PremiumPayment();
        payment.setStatus("PENDING");
        payment.setAmount(new BigDecimal("500.00"));
        payment.setIdempotencyKey("payment-key-123");

        when(premiumPaymentRepository.findById(1L))
                .thenReturn(Optional.of(payment));

        PaymentGatewayResult gatewayResult =
                new PaymentGatewayResult(
                        PaymentGatewayOutcome.SUCCESS,
                        "txn-123",
                        null
                );

        when(paymentGatewayClient.charge(any(), any(), any(), any()))
                .thenReturn(gatewayResult);

        when(premiumPaymentRepository.save(payment))
                .thenReturn(payment);

        PremiumPaymentResponse response =
                premiumPaymentService.processPayment(1L, "pm_test_123");

        assertEquals("PAID", response.status());

        verify(paymentGatewayClient)
                .charge(any(), any(), any(), any());

        verify(premiumPaymentRepository)
                .save(payment);
    }

    @Test
    void shouldMarkPaymentFailedWhenGatewayFails() {

        PremiumPayment payment = new PremiumPayment();
        payment.setStatus("PENDING");
        payment.setAmount(new BigDecimal("500.00"));
        payment.setIdempotencyKey("payment-key-123");

        when(premiumPaymentRepository.findById(1L))
                .thenReturn(Optional.of(payment));

        PaymentGatewayResult gatewayResult =
                new PaymentGatewayResult(
                        PaymentGatewayOutcome.FAILED,
                        null,
                        "Gateway failed"
                );

        when(paymentGatewayClient.charge(
                any(),
                any(),
                any(),
                any()
        )).thenReturn(gatewayResult);

        when(premiumPaymentRepository.save(payment))
                .thenReturn(payment);

        PremiumPaymentResponse response =
                premiumPaymentService.processPayment(1L, "pm_test_123");

        assertEquals("FAILED", response.status());

        verify(paymentGatewayClient)
                .charge(any(), any(), any(), any());

        verify(premiumPaymentRepository)
                .save(payment);
    }

    @Test
    void shouldKeepPaymentPendingWhenGatewayTechnicalFailureOccurs() {

        PremiumPayment payment = new PremiumPayment();

        ReflectionTestUtils.setField(payment, "id", 1L);

        payment.setStatus(PaymentStatus.PENDING.name());
        payment.setAmount(new BigDecimal("100.00"));
        payment.setIdempotencyKey("idem-123");

        when(premiumPaymentRepository.findById(1L))
                .thenReturn(Optional.of(payment));

        when(paymentGatewayClient.charge(
                eq(1L),
                eq(new BigDecimal("100.00")),
                eq("idem-123"),
                eq("pm_test_123")
        )).thenThrow(
                new PaymentGatewayException(
                        "Unable to process payment through Stripe",
                        new RuntimeException("Simulated timeout")
                )
        );

        assertThrows(
                PaymentGatewayException.class,
                () -> premiumPaymentService.processPayment(
                        1L,
                        "pm_test_123"
                )
        );

        assertEquals(
                PaymentStatus.PENDING.name(),
                payment.getStatus()
        );

        verify(premiumPaymentRepository, never())
                .save(any(PremiumPayment.class));
    }
}
