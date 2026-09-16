package com.policypulse.billing.service;

import com.policypulse.billing.domain.StripeWebhookEvent;
import com.policypulse.billing.repository.StripeWebhookEventRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;

@Service
public class StripeWebhookEventService {

    private final StripeWebhookEventRepository repository;

    public StripeWebhookEventService(
            StripeWebhookEventRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public boolean registerEvent(
            String eventId,
            String eventType) {

        int inserted = repository.insertIfAbsent(
                eventId,
                eventType,
                OffsetDateTime.now()
        );

        // Brand-new event was inserted.
        if (inserted == 1) {
            return true;
        }

        // Event already existed.
        StripeWebhookEvent existingEvent =
                repository.findByEventId(eventId)
                        .orElseThrow(() ->
                                new IllegalStateException(
                                        "Webhook event should exist: " + eventId
                                )
                        );

        // Already successfully handled.
        if ("PROCESSED".equals(existingEvent.getStatus())) {
            return false;
        }

        // Still RECEIVED means previous processing did not finish.
        // Allow it to be processed again.
        return true;
    }

    @Transactional
    public void markProcessed(String eventId) {

        StripeWebhookEvent webhookEvent =
                repository.findByEventId(eventId)
                        .orElseThrow();

        webhookEvent.setStatus("PROCESSED");
        webhookEvent.setProcessedAt(OffsetDateTime.now());

        repository.save(webhookEvent);
    }
}