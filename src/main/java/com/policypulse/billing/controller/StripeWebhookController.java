package com.policypulse.billing.controller;

import com.policypulse.billing.service.PremiumPaymentService;
import com.policypulse.billing.service.StripeWebhookEventService;
import com.stripe.model.Event;
import com.stripe.model.PaymentIntent;
import com.stripe.net.Webhook;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/webhooks")
public class StripeWebhookController {

    private final PremiumPaymentService premiumPaymentService;
    private final StripeWebhookEventService stripeWebhookEventService;
    private final String webhookSecret;

    public StripeWebhookController(
            PremiumPaymentService premiumPaymentService,
            StripeWebhookEventService stripeWebhookEventService,
            @Value("${billing.gateway.stripe.webhook-secret}")
            String webhookSecret) {

        this.premiumPaymentService = premiumPaymentService;
        this.stripeWebhookEventService = stripeWebhookEventService;
        this.webhookSecret = webhookSecret;
    }

    @PostMapping("/stripe")
    public ResponseEntity<Void> handleStripeWebhook(
            @RequestBody String payload,
            @RequestHeader("Stripe-Signature") String signature) {

        if (webhookSecret == null || webhookSecret.isBlank()) {
            return ResponseEntity.status(503).build();
        }
        try {
            Event event = Webhook.constructEvent(
                    payload,
                    signature,
                    webhookSecret
            );

            boolean shouldProcess =
                    stripeWebhookEventService.registerEvent(
                            event.getId(),
                            event.getType()
                    );

            if (!shouldProcess) {
                return ResponseEntity.ok().build();
            }

            Object stripeObject =
                    event.getDataObjectDeserializer()
                            .getObject()
                            .orElse(null);

            if (!(stripeObject instanceof PaymentIntent paymentIntent)) {
                stripeWebhookEventService.markProcessed(event.getId());
                return ResponseEntity.ok().build();
            }

            String paymentIdValue =
                    paymentIntent.getMetadata()
                            .get("policyPulsePaymentId");

            if (paymentIdValue == null) {
                stripeWebhookEventService.markProcessed(event.getId());
                return ResponseEntity.ok().build();
            }

            Long paymentId = Long.valueOf(paymentIdValue);

            if ("payment_intent.succeeded".equals(event.getType())) {

                premiumPaymentService.handleGatewaySuccess(
                        paymentId,
                        paymentIntent.getId()
                );

            } else if ("payment_intent.payment_failed"
                    .equals(event.getType())) {

                String failureReason =
                        paymentIntent.getLastPaymentError() != null
                                ? paymentIntent.getLastPaymentError()
                                .getMessage()
                                : "Payment failed";

                premiumPaymentService.handleGatewayFailure(
                        paymentId,
                        failureReason
                );
            }

            stripeWebhookEventService.markProcessed(event.getId());

            return ResponseEntity.ok().build();

        } catch (Exception ex) {
            return ResponseEntity.badRequest().build();
        }
    }
}