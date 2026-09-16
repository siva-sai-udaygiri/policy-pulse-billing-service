package com.policypulse.billing.event;

import tools.jackson.databind.JsonNode;

import java.time.OffsetDateTime;
import java.util.UUID;

public record KafkaEventEnvelope(
        UUID eventId,
        String eventType,
        Integer eventVersion,
        String aggregateType,
        Long aggregateId,
        OffsetDateTime occurredAt,
        JsonNode payload
) {
}