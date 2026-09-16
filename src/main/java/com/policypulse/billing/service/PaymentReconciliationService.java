package com.policypulse.billing.service;

import com.policypulse.billing.domain.PaymentStatus;
import com.policypulse.billing.domain.PremiumPayment;
import com.policypulse.billing.gateway.PaymentGatewayClient;
import com.policypulse.billing.gateway.PaymentGatewayResult;
import com.policypulse.billing.repository.PremiumPaymentRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;

@Service
public class PaymentReconciliationService {

    private final PremiumPaymentRepository premiumPaymentRepository;
    private final PaymentGatewayClient paymentGatewayClient;
    private final PremiumPaymentService premiumPaymentService;
    private final Duration pendingThreshold;

    public PaymentReconciliationService(
            PremiumPaymentRepository premiumPaymentRepository,
            PaymentGatewayClient paymentGatewayClient,
            PremiumPaymentService premiumPaymentService,
            @Value("${billing.reconciliation.pending-threshold}")
            Duration pendingThreshold
    ) {
        this.premiumPaymentRepository = premiumPaymentRepository;
        this.paymentGatewayClient = paymentGatewayClient;
        this.premiumPaymentService = premiumPaymentService;
        this.pendingThreshold = pendingThreshold;
    }

    public void reconcileStalePendingPayments() {

        OffsetDateTime cutoff =
                OffsetDateTime.now().minus(pendingThreshold);

        List<PremiumPayment> stalePayments =
                premiumPaymentRepository
                        .findByStatusAndUpdatedAtBeforeAndGatewayTransactionIdIsNotNull(
                                PaymentStatus.PENDING.name(),
                                cutoff
                        );

        for (PremiumPayment payment : stalePayments) {

            PaymentGatewayResult result =
                    paymentGatewayClient.getPaymentStatus(
                            payment.getGatewayTransactionId()
                    );

            switch (result.outcome()) {

                case SUCCESS ->
                        premiumPaymentService.handleGatewaySuccess(
                                payment.getId(),
                                result.transactionId()
                        );

                case FAILED ->
                        premiumPaymentService.handleGatewayFailure(
                                payment.getId(),
                                result.failureReason()
                        );

                case PENDING -> {
                    // Stripe still has no final result.
                    // Leave the payment as PENDING.
                }
            }
        }
    }
}