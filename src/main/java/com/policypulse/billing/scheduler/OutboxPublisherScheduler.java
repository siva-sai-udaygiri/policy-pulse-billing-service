package com.policypulse.billing.scheduler;

import com.policypulse.billing.service.OutboxPublisherService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class OutboxPublisherScheduler {

    private final OutboxPublisherService outboxPublisherService;

    public OutboxPublisherScheduler(
            OutboxPublisherService outboxPublisherService) {
        this.outboxPublisherService = outboxPublisherService;
    }

    @Scheduled(fixedDelayString = "${billing.kafka.outbox-publish-interval}")
    public void publishOutboxEvents() {
        outboxPublisherService.publishPendingEvents();
    }
}