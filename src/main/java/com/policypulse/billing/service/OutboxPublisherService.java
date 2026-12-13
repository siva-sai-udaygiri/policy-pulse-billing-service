package com.policypulse.billing.service;

import com.policypulse.billing.domain.OutboxEvent;
import com.policypulse.billing.domain.OutboxEventStatus;
import com.policypulse.billing.event.KafkaEventEnvelope;
import com.policypulse.billing.repository.OutboxEventRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Service
public class OutboxPublisherService {

    private static final Logger log = LoggerFactory.getLogger(OutboxPublisherService.class);

    private final OutboxEventRepository outboxEventRepository;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final String paymentTopic;
    private final ObjectMapper objectMapper;
    private final int maxRetries;

    public OutboxPublisherService(
            OutboxEventRepository outboxEventRepository,
            KafkaTemplate<String, String> kafkaTemplate,
            ObjectMapper objectMapper,
            @Value("${billing.kafka.payment-topic}") String paymentTopic,
            @Value("${billing.kafka.outbox-max-retries}") int maxRetries) {

        this.outboxEventRepository = outboxEventRepository;
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
        this.paymentTopic = paymentTopic;
        this.maxRetries = maxRetries;
        
    }

    @Transactional
    public void publishPendingEvents() {

        List<OutboxEvent> events =
                outboxEventRepository
                        .findPendingEventsForPublishing();

        for (OutboxEvent event : events) {
          try {
            JsonNode payload =
                    objectMapper.readTree(event.getPayload());

            KafkaEventEnvelope envelope =
                    new KafkaEventEnvelope(
                            event.getEventId(),
                            event.getEventType(),
                            event.getEventVersion(),
                            event.getAggregateType(),
                            event.getAggregateId(),
                            event.getCreatedAt(),
                            payload
                    );

            String message =
                    objectMapper.writeValueAsString(envelope);

                kafkaTemplate.send(
                                paymentTopic,
                                event.getAggregateId().toString(),
                                message
                        )
                        .get(10, TimeUnit.SECONDS);

                event.setStatus(OutboxEventStatus.PUBLISHED);
                event.setPublishedAt(OffsetDateTime.now());
                event.setLastError(null);

            } catch (Exception exception) {

                if (exception instanceof InterruptedException) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException("Outbox publishing interrupted", exception);
                }

                int nextRetryCount =
                        event.getRetryCount() + 1;

                event.setRetryCount(nextRetryCount);
                event.setLastError("Kafka publication failed: " + exception.getClass().getSimpleName());
                event.setNextAttemptAt(OffsetDateTime.now().plusSeconds(
                        Math.min(300, 5L * (1L << Math.min(nextRetryCount - 1, 6)))));

                if (nextRetryCount >= maxRetries) {
                    event.setStatus(OutboxEventStatus.FAILED);
                }
                log.warn("Outbox publish failed eventId={} retry={} status={}",
                        event.getEventId(), nextRetryCount, event.getStatus());
            }

            event.setUpdatedAt(OffsetDateTime.now());
            outboxEventRepository.save(event);
        }
    }
}
