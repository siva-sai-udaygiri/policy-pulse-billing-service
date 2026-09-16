package com.policypulse.billing.service;

import com.policypulse.billing.domain.OutboxEvent;
import com.policypulse.billing.dto.CreatePremiumPaymentRequest;
import com.policypulse.billing.gateway.PaymentGatewayClient;
import com.policypulse.billing.repository.OutboxEventRepository;
import com.policypulse.billing.repository.PremiumPaymentRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@Testcontainers
@DataJpaTest
@AutoConfigureTestDatabase(
        replace = AutoConfigureTestDatabase.Replace.NONE
)
@Import({
        PremiumPaymentService.class,
        OutboxEventService.class
})
class PremiumPaymentOutboxRollbackIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:16-alpine");

    @Autowired
    private PremiumPaymentService premiumPaymentService;

    @Autowired
    private PremiumPaymentRepository premiumPaymentRepository;

    @MockitoBean
    private OutboxEventRepository outboxEventRepository;

    @MockitoBean
    private PaymentGatewayClient paymentGatewayClient;

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void shouldRollbackPaymentWhenOutboxInsertFails() {

        String idempotencyKey =
                "rollback-payment-key-1";

        CreatePremiumPaymentRequest request =
                new CreatePremiumPaymentRequest(
                        1001L,
                        new BigDecimal("500.00"),
                        LocalDate.of(2026, 9, 20)
                );

        when(outboxEventRepository.save(any(OutboxEvent.class)))
                .thenThrow(
                        new RuntimeException("Outbox insert failed")
                );

        assertThrows(
                RuntimeException.class,
                () -> premiumPaymentService.createPayment(
                        idempotencyKey,
                        request
                )
        );

        assertTrue(
                premiumPaymentRepository
                        .findByIdempotencyKey(idempotencyKey)
                        .isEmpty()
        );
    }
}