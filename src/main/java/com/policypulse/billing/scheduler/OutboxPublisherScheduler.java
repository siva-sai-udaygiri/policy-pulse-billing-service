package com.policypulse.billing.scheduler;

import com.policypulse.billing.service.OutboxPublisherService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(
        name = "billing.kafka.outbox-enabled", havingValue = "true", matchIfMissing = true)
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
