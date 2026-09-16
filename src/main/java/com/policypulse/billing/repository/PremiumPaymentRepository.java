package com.policypulse.billing.repository;

import com.policypulse.billing.domain.PremiumPayment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

public interface PremiumPaymentRepository
        extends JpaRepository<PremiumPayment, Long> {

    List<PremiumPayment> findByPolicyId(Long policyId);

    Optional<PremiumPayment> findByIdempotencyKey(String idempotencyKey);

    List<PremiumPayment>
    findByStatusAndUpdatedAtBeforeAndGatewayTransactionIdIsNotNull(
            String status,
            OffsetDateTime cutoff
    );
}