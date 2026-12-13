package com.policypulse.billing.service;

import com.policypulse.billing.domain.OutboxEvent;
import com.policypulse.billing.domain.OutboxEventStatus;
import com.policypulse.billing.domain.PremiumPayment;
import com.policypulse.billing.dto.CreatePremiumPaymentRequest;
import com.policypulse.billing.dto.PremiumPaymentResponse;
import com.policypulse.billing.gateway.PaymentGatewayClient;
import com.policypulse.billing.repository.OutboxEventRepository;
import com.policypulse.billing.repository.PremiumPaymentRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@Testcontainers
@DataJpaTest
@AutoConfigureTestDatabase(
        replace = AutoConfigureTestDatabase.Replace.NONE
)
@Import({
        PremiumPaymentService.class,
        OutboxEventService.class
})
class PremiumPaymentOutboxIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:16-alpine");

    @Autowired
    private PremiumPaymentService premiumPaymentService;

    @Autowired
    private PremiumPaymentRepository premiumPaymentRepository;

    @Autowired
    private OutboxEventRepository outboxEventRepository;

    @MockitoBean
    private PaymentGatewayClient paymentGatewayClient;

    @Test
    void shouldSavePaymentAndOutboxEventTogether() {

        CreatePremiumPaymentRequest request =
                new CreatePremiumPaymentRequest(
                        1001L,
                        new BigDecimal("500.00"),
                        LocalDate.of(2026, 9, 15)
                );

        PremiumPaymentResponse response =
                premiumPaymentService.createPayment(
                        "integration-payment-key-1",
                        request
                );

        // Verify actual payment table
        PremiumPayment payment =
                premiumPaymentRepository
                        .findById(response.id())
                        .orElseThrow();

        assertEquals(
                "PENDING",
                payment.getStatus()
        );

        assertEquals(
                1001L,
                payment.getPolicyId()
        );

        // Verify outbox table
        List<OutboxEvent> events =
                outboxEventRepository.findAll();

        assertEquals(
                1,
                events.size()
        );

        OutboxEvent event =
                events.get(0);

        assertEquals(
                "PAYMENT",
                event.getAggregateType()
        );

        assertEquals(
                payment.getId(),
                event.getAggregateId()
        );

        assertEquals(
                "payment.created",
                event.getEventType()
        );

        assertEquals(
                1,
                event.getEventVersion()
        );

        assertEquals(
                OutboxEventStatus.PENDING,
                event.getStatus()
        );

        assertTrue(
                event.getPayload()
                        .contains("\"status\": \"PENDING\"")
        );
    }

    @Test
    void gatewayFailureCreatesOneEventAndNeverDowngradesPaidPayment() {
        var payment = premiumPaymentService.createPayment("failure-notification-test",
                new CreatePremiumPaymentRequest(1001L, new BigDecimal("500.00"), LocalDate.now().plusDays(5)));
        premiumPaymentService.handleGatewayFailure(payment.id(), "Declined");
        premiumPaymentService.handleGatewayFailure(payment.id(), "Duplicate decline");
        assertEquals(1, outboxEventRepository.findAll().stream()
                .filter(event -> event.getEventType().equals("payment.failed")).count());
        premiumPaymentService.handleGatewaySuccess(payment.id(), "intent-success");
        premiumPaymentService.handleGatewayFailure(payment.id(), "Delayed decline");
        assertEquals("PAID", premiumPaymentService.getPaymentById(payment.id()).status());
        assertEquals(1, outboxEventRepository.findAll().stream()
                .filter(event -> event.getEventType().equals("payment.paid")).count());
    }
}
