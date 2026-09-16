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

import java.time.OffsetDateTime;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Service
public class OutboxPublisherService {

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

            try {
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

                int nextRetryCount =
                        event.getRetryCount() + 1;

                event.setRetryCount(nextRetryCount);
                event.setLastError(exception.getMessage());

                if (nextRetryCount >= maxRetries) {
                    event.setStatus(OutboxEventStatus.FAILED);
                } }

            outboxEventRepository.save(event);
        }
    }
}