package com.policypulse.billing.repository;

import com.policypulse.billing.domain.StripeWebhookEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.Optional;

public interface StripeWebhookEventRepository
        extends JpaRepository<StripeWebhookEvent, Long> {
    @Modifying
    @Query(value = """
        INSERT INTO stripe_webhook_event
            (event_id, event_type, status, created_at)
        VALUES
            (:eventId, :eventType, 'RECEIVED', :createdAt)
        ON CONFLICT (event_id) DO NOTHING
        """, nativeQuery = true)
    int insertIfAbsent(
            @Param("eventId") String eventId,
            @Param("eventType") String eventType,
            @Param("createdAt") OffsetDateTime createdAt
    );

    boolean existsByEventId(String eventId);
    Optional<StripeWebhookEvent> findByEventId(String eventId);
}