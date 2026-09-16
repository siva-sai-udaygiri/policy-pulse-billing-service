package com.policypulse.billing.service;

import com.policypulse.billing.domain.OutboxEvent;
import com.policypulse.billing.domain.OutboxEventStatus;
import com.policypulse.billing.repository.OutboxEventRepository;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.util.UUID;

@Service
public class OutboxEventService {

    private final OutboxEventRepository outboxEventRepository;

    public OutboxEventService(
            OutboxEventRepository outboxEventRepository) {
           this.outboxEventRepository = outboxEventRepository;
    }

    public OutboxEvent createEvent(
            String aggregateType,
            Long aggregateId,
            String eventType,
            String payload) {

        OutboxEvent event = new OutboxEvent();

        event.setEventId(UUID.randomUUID());
        event.setAggregateType(aggregateType);
        event.setAggregateId(aggregateId);
        event.setEventType(eventType);
        event.setEventVersion(1);
        event.setPayload(payload);
        event.setStatus(OutboxEventStatus.PENDING);
        event.setRetryCount(0);
        event.setCreatedAt(OffsetDateTime.now());

        return outboxEventRepository.save(event);
    }
}