package com.policypulse.billing.service;

import com.policypulse.billing.domain.OutboxEvent;
import com.policypulse.billing.domain.OutboxEventStatus;
import com.policypulse.billing.event.KafkaEventEnvelope;
import com.policypulse.billing.repository.OutboxEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OutboxPublisherServiceTest {

    @Mock
    private OutboxEventRepository outboxEventRepository;

    @Mock
    private KafkaTemplate<String, String> kafkaTemplate;

    @Mock
    private ObjectMapper objectMapper;

    private OutboxPublisherService outboxPublisherService;
    private static final int MAX_RETRIES = 5;

    @BeforeEach
    void setUp() {

        outboxPublisherService =
                new OutboxPublisherService(
                        outboxEventRepository,
                        kafkaTemplate,
                        objectMapper,
                        "payment-events",  MAX_RETRIES
                );
    }

    @Test
    void shouldMarkEventPublishedWhenKafkaSendSucceeds()
            throws Exception {

        OutboxEvent event = createPendingEvent();

        when(outboxEventRepository
                .findPendingEventsForPublishing())
                .thenReturn(List.of(event));

        JsonNode payloadNode = mock(JsonNode.class);

        when(objectMapper.readTree(event.getPayload()))
                .thenReturn(payloadNode);

        when(objectMapper.writeValueAsString(
                any(KafkaEventEnvelope.class)))
                .thenReturn("{\"eventType\":\"payment.paid\"}");

        CompletableFuture<SendResult<String, String>> future =
                CompletableFuture.completedFuture(null);

        when(kafkaTemplate.send(
                eq("payment-events"),
                eq("50"),
                anyString()))
                .thenReturn(future);

        outboxPublisherService.publishPendingEvents();

        assertEquals(
                OutboxEventStatus.PUBLISHED,
                event.getStatus()
        );

        assertNotNull(
                event.getPublishedAt()
        );

        assertNull(
                event.getLastError()
        );

        verify(outboxEventRepository)
                .save(event);
    }

    @Test
    void shouldKeepPendingAndIncrementRetryWhenKafkaSendFails()
            throws Exception {

        OutboxEvent event = createPendingEvent();

        when(outboxEventRepository
                .findPendingEventsForPublishing())
                .thenReturn(List.of(event));

        JsonNode payloadNode = mock(JsonNode.class);

        when(objectMapper.readTree(event.getPayload()))
                .thenReturn(payloadNode);

        when(objectMapper.writeValueAsString(
                any(KafkaEventEnvelope.class)))
                .thenReturn("{\"eventType\":\"payment.paid\"}");

        CompletableFuture<SendResult<String, String>> future =
                new CompletableFuture<>();

        future.completeExceptionally(
                new RuntimeException("Kafka unavailable")
        );

        when(kafkaTemplate.send(
                eq("payment-events"),
                eq("50"),
                anyString()))
                .thenReturn(future);

        outboxPublisherService.publishPendingEvents();

        assertEquals(
                OutboxEventStatus.PENDING,
                event.getStatus()
        );

        assertEquals(
                1,
                event.getRetryCount()
        );

        assertNotNull(
                event.getLastError()
        );

        verify(outboxEventRepository)
                .save(event);
    }

    private OutboxEvent createPendingEvent() {

        OutboxEvent event = new OutboxEvent();

        event.setEventId(UUID.randomUUID());
        event.setAggregateType("PAYMENT");
        event.setAggregateId(50L);
        event.setEventType("payment.paid");
        event.setEventVersion(1);

        event.setPayload("""
                {
                  "paymentId": 50,
                  "policyId": 1001,
                  "status": "PAID"
                }
                """);

        event.setStatus(OutboxEventStatus.PENDING);
        event.setRetryCount(0);
        event.setCreatedAt(OffsetDateTime.now());

        return event;
    }

    @Test
    void malformedPayloadConsumesRetryBudgetWithoutBlockingFollowingEvents() {
        OutboxEvent poison = createPendingEvent();
        poison.setPayload("{broken-json");
        poison.setRetryCount(MAX_RETRIES - 1);
        OutboxEvent healthy = createPendingEvent();
        when(outboxEventRepository.findPendingEventsForPublishing()).thenReturn(List.of(poison, healthy));
        var realMapper = new ObjectMapper();
        when(kafkaTemplate.send(eq("payment-events"), eq("50"), anyString()))
                .thenReturn(CompletableFuture.completedFuture(null));

        new OutboxPublisherService(outboxEventRepository, kafkaTemplate, realMapper,
                "payment-events", MAX_RETRIES).publishPendingEvents();

        assertEquals(OutboxEventStatus.FAILED, poison.getStatus());
        assertEquals(MAX_RETRIES, poison.getRetryCount());
        assertEquals(OutboxEventStatus.PUBLISHED, healthy.getStatus());
        verify(kafkaTemplate, times(1)).send(eq("payment-events"), eq("50"), anyString());
    }
    @Test
    void shouldMarkEventFailedWhenMaxRetriesReached()
            throws Exception {

        OutboxEvent event = createPendingEvent();

        // Already failed 4 times.
        // This attempt will be the 5th failure.
        event.setRetryCount(4);

        when(outboxEventRepository
                .findPendingEventsForPublishing())
                .thenReturn(List.of(event));

        JsonNode payloadNode = mock(JsonNode.class);

        when(objectMapper.readTree(event.getPayload()))
                .thenReturn(payloadNode);

        when(objectMapper.writeValueAsString(
                any(KafkaEventEnvelope.class)))
                .thenReturn("{\"eventType\":\"payment.paid\"}");

        CompletableFuture<SendResult<String, String>> future =
                new CompletableFuture<>();

        future.completeExceptionally(
                new RuntimeException("Kafka unavailable")
        );

        when(kafkaTemplate.send(
                eq("payment-events"),
                eq("50"),
                anyString()))
                .thenReturn(future);

        outboxPublisherService.publishPendingEvents();

        assertEquals(
                MAX_RETRIES,
                event.getRetryCount()
        );

        assertEquals(
                OutboxEventStatus.FAILED,
                event.getStatus()
        );

        assertNotNull(
                event.getLastError()
        );

        verify(outboxEventRepository)
                .save(event);
    }
}
