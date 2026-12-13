package com.policypulse.billing.service;

import com.policypulse.billing.domain.PaymentStatus;
import com.policypulse.billing.domain.PremiumPayment;
import com.policypulse.billing.dto.CreatePremiumPaymentRequest;
import com.policypulse.billing.dto.PremiumPaymentResponse;
import com.policypulse.billing.dto.UpdatePaymentStatusRequest;
import com.policypulse.billing.exception.InvalidPaymentStatusTransitionException;
import com.policypulse.billing.exception.PaymentNotFoundException;
import com.policypulse.billing.gateway.PaymentGatewayClient;
import com.policypulse.billing.gateway.PaymentGatewayResult;
import com.policypulse.billing.repository.PremiumPaymentRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
public class PremiumPaymentService {

    private final PremiumPaymentRepository premiumPaymentRepository;
    private final PaymentGatewayClient paymentGatewayClient;
    private final OutboxEventService outboxEventService;

    public PremiumPaymentService(
            PremiumPaymentRepository premiumPaymentRepository,
            PaymentGatewayClient paymentGatewayClient,
            OutboxEventService outboxEventService
    ) {
        this.premiumPaymentRepository = premiumPaymentRepository;
        this.paymentGatewayClient = paymentGatewayClient;
        this.outboxEventService = outboxEventService;
    }

    @Transactional
    public PremiumPaymentResponse createPayment(
            String idempotencyKey,
            CreatePremiumPaymentRequest request) {

        Optional<PremiumPayment> existingPayment =
                premiumPaymentRepository.findByIdempotencyKey(idempotencyKey);

        if (existingPayment.isPresent()) {
            return toResponse(existingPayment.get());
        }

        PremiumPayment payment = new PremiumPayment();

        payment.setPolicyId(request.policyId());
        payment.setAmount(request.amount());
        payment.setDueDate(request.dueDate());
        payment.setStatus(PaymentStatus.PENDING.name());
        payment.setIdempotencyKey(idempotencyKey);

        PremiumPayment savedPayment =
                premiumPaymentRepository.save(payment);

        createPaymentOutboxEvent(
                savedPayment,
                "payment.created"
        );

        return toResponse(savedPayment);
    }

    private PremiumPaymentResponse toResponse(
            PremiumPayment payment
    ) {
        return new PremiumPaymentResponse(
                payment.getId(),
                payment.getPolicyId(),
                payment.getAmount(),
                payment.getDueDate(),
                payment.getStatus(),
                payment.getCreatedAt(),
                payment.getUpdatedAt(),
                payment.getVersion(),
                payment.getRetryCount(),
                payment.getGatewayTransactionId(),
                payment.getFailureReason()
        );
    }

    public PremiumPaymentResponse getPaymentById(Long id) {

        PremiumPayment payment = premiumPaymentRepository.findById(id)
                .orElseThrow(() -> new PaymentNotFoundException(id));

        return toResponse(payment);
    }

    public List<PremiumPaymentResponse> getPaymentsByPolicyId(Long policyId) {

        return premiumPaymentRepository.findByPolicyId(policyId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public PremiumPaymentResponse updatePaymentStatus(
            Long id,
            UpdatePaymentStatusRequest request
    ) {

        PremiumPayment payment = premiumPaymentRepository.findById(id)
                .orElseThrow(() -> new PaymentNotFoundException(id));

        PaymentStatus currentStatus =
                PaymentStatus.valueOf(payment.getStatus());

        PaymentStatus newStatus = request.status();

        boolean validTransition =
                (currentStatus == PaymentStatus.PENDING &&
                        (newStatus == PaymentStatus.PAID ||
                                newStatus == PaymentStatus.FAILED))
                        ||
                        (currentStatus == PaymentStatus.FAILED &&
                                newStatus == PaymentStatus.PENDING);

        if (!validTransition) {
            throw new InvalidPaymentStatusTransitionException(
                    currentStatus.name(),
                    newStatus.name()
            );
        }

        payment.setStatus(newStatus.name());

        PremiumPayment savedPayment =
                premiumPaymentRepository.save(payment);

        if (newStatus == PaymentStatus.PAID) {
            createPaymentOutboxEvent(
                    savedPayment,
                    "payment.paid"
            );
        }

        if (newStatus == PaymentStatus.FAILED) {
            createPaymentOutboxEvent(
                    savedPayment,
                    "payment.failed"
            );
        }

        return toResponse(savedPayment);
    }
    @Transactional
    public PremiumPaymentResponse retryPayment(Long id) {

        PremiumPayment payment = premiumPaymentRepository.findById(id)
                .orElseThrow(() -> new PaymentNotFoundException(id));

        PaymentStatus currentStatus =
                PaymentStatus.valueOf(payment.getStatus());

        if (currentStatus != PaymentStatus.FAILED) {
            throw new InvalidPaymentStatusTransitionException(
                    currentStatus.name(),
                    PaymentStatus.PENDING.name()
            );
        }

        payment.setRetryCount(payment.getRetryCount() + 1);
        payment.setStatus(PaymentStatus.PENDING.name());

        PremiumPayment savedPayment =
                premiumPaymentRepository.save(payment);

        return toResponse(savedPayment);
    }

    @Transactional
    public PremiumPaymentResponse processPayment(
            Long id,
            String paymentMethodId) {

        PremiumPayment payment = premiumPaymentRepository.findById(id)
                .orElseThrow(() -> new PaymentNotFoundException(id));

        PaymentStatus currentStatus =
                PaymentStatus.valueOf(payment.getStatus());

        if (currentStatus != PaymentStatus.PENDING) {
            throw new InvalidPaymentStatusTransitionException(
                    currentStatus.name(),
                    PaymentStatus.PENDING.name()
            );
        }

        PaymentGatewayResult result =
                paymentGatewayClient.charge(
                        payment.getId(),
                        payment.getAmount(),
                        payment.getIdempotencyKey(),
                        paymentMethodId
                );

        switch (result.outcome()) {

            case SUCCESS -> {
                payment.setStatus(PaymentStatus.PAID.name());
                payment.setGatewayTransactionId(result.transactionId());
                payment.setFailureReason(null);
            }

            case FAILED -> {
                payment.setStatus(PaymentStatus.FAILED.name());
                payment.setGatewayTransactionId(result.transactionId());
                payment.setFailureReason(result.failureReason());
            }

            case PENDING -> {
                payment.setStatus(PaymentStatus.PENDING.name());
                payment.setGatewayTransactionId(result.transactionId());
                payment.setFailureReason(null);
            }
        }

        PremiumPayment savedPayment =
                premiumPaymentRepository.save(payment);

        switch (result.outcome()) {

            case SUCCESS ->
                    createPaymentOutboxEvent(
                            savedPayment,
                            "payment.paid"
                    );

            case FAILED ->
                    createPaymentOutboxEvent(
                            savedPayment,
                            "payment.failed"
                    );

            case PENDING -> {
                // No final event yet.
                // Webhook or reconciliation will finalize it later.
            }
        }

        return toResponse(savedPayment);
    }
    @Transactional
    public void handleGatewaySuccess(
            Long paymentId,
            String transactionId) {

        PremiumPayment payment =
                premiumPaymentRepository.findById(paymentId)
                        .orElseThrow(
                                () -> new PaymentNotFoundException(paymentId)
                        );

        // Already PAID — do not process the same success again
        if (PaymentStatus.PAID.name()
                .equals(payment.getStatus())) {
            return;
        }

        payment.setStatus(PaymentStatus.PAID.name());
        payment.setGatewayTransactionId(transactionId);
        payment.setFailureReason(null);

        premiumPaymentRepository.save(payment);

        createPaymentOutboxEvent(
                payment,
                "payment.paid"
        );
    }

    @Transactional
    public void handleGatewayFailure(
            Long paymentId,
            String failureReason) {

        PremiumPayment payment =
                premiumPaymentRepository.findById(paymentId)
                        .orElseThrow(
                                () -> new PaymentNotFoundException(paymentId)
                        );

        // PAID is final — never downgrade it because of an old failure event
        if (PaymentStatus.PAID.name().equals(payment.getStatus())) {
            return;
        }

        // Already failed — nothing new happened
        if (PaymentStatus.FAILED.name().equals(payment.getStatus())) {
            return;
        }

        payment.setStatus(PaymentStatus.FAILED.name());
        payment.setGatewayTransactionId(null);
        payment.setFailureReason(failureReason);

        premiumPaymentRepository.save(payment);

        createPaymentOutboxEvent(payment, "payment.failed");
    }

    private void createPaymentOutboxEvent(
            PremiumPayment payment,
            String eventType) {

        String payload = """
            {
              "paymentId": %d,
              "policyId": %d,
              "status": "%s"
            }
            """.formatted(
                payment.getId(),
                payment.getPolicyId(),
                payment.getStatus()
        );

        outboxEventService.createEvent(
                "PAYMENT",
                payment.getId(),
                eventType,
                payload
        );
    }
}
