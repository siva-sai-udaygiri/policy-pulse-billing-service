package com.policypulse.billing.gateway;

import com.stripe.StripeClient;
import com.stripe.exception.CardException;
import com.stripe.exception.StripeException;
import com.stripe.model.PaymentIntent;
import com.stripe.net.RequestOptions;
import com.stripe.param.PaymentIntentCreateParams;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.resilience.annotation.Retryable;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

@Component
@ConditionalOnProperty(
        name = "billing.gateway.provider",
        havingValue = "stripe"
)
public class StripePaymentGatewayClient implements PaymentGatewayClient {

    private final StripeClient stripeClient;

    public StripePaymentGatewayClient(StripeClient stripeClient) {
        this.stripeClient = stripeClient;
    }

    @Override
    @Retryable(
            includes = PaymentGatewayException.class,
            maxRetriesString = "${billing.gateway.retry.max-retries}",
            delayString = "${billing.gateway.retry.delay}"
    )
    public PaymentGatewayResult charge(
            Long paymentId,
            BigDecimal amount,
            String idempotencyKey,
            String paymentMethodId) {

        try {

            long amountInCents =
                    amount.movePointRight(2).longValueExact();

            PaymentIntentCreateParams params =
                    PaymentIntentCreateParams.builder()
                            .setAmount(amountInCents)
                            .setCurrency("usd")
                            .setPaymentMethod(paymentMethodId)
                            .setConfirm(true)
                            .addPaymentMethodType("card")
                            .putMetadata(
                                    "policyPulsePaymentId",
                                    paymentId.toString()
                            )
                            .build();

            RequestOptions requestOptions =
                    RequestOptions.builder()
                            .setIdempotencyKey(idempotencyKey)
                            .build();

            PaymentIntent paymentIntent =
                    stripeClient.v1()
                            .paymentIntents()
                            .create(params, requestOptions);

            String stripeStatus = paymentIntent.getStatus();

            if ("succeeded".equalsIgnoreCase(stripeStatus)) {

                return new PaymentGatewayResult(
                        PaymentGatewayOutcome.SUCCESS,
                        paymentIntent.getId(),
                        null
                );
            }

            if ("canceled".equalsIgnoreCase(stripeStatus)
                    || "requires_payment_method".equalsIgnoreCase(stripeStatus)) {

                String failureReason =
                        paymentIntent.getLastPaymentError() != null
                                ? paymentIntent.getLastPaymentError().getMessage()
                                : "Stripe payment status: " + stripeStatus;

                return new PaymentGatewayResult(
                        PaymentGatewayOutcome.FAILED,
                        paymentIntent.getId(),
                        failureReason
                );
            }

            // processing, requires_action,
            // requires_confirmation, requires_capture, etc.
            return new PaymentGatewayResult(
                    PaymentGatewayOutcome.PENDING,
                    paymentIntent.getId(),
                    null
            );

        } catch (CardException ex) {

            // Real payment/card decline
            return new PaymentGatewayResult(
                    PaymentGatewayOutcome.FAILED,
                    null,
                    ex.getMessage()
            );

        } catch (StripeException ex) {

            // Stripe/network/API technical problem
            throw new PaymentGatewayException(
                    "Unable to process payment through Stripe",
                    ex
            );

        } catch (ArithmeticException ex) {

            throw new PaymentGatewayException(
                    "Invalid payment amount",
                    ex
            );
        }
    }
    @Override
    public PaymentGatewayResult getPaymentStatus(
            String transactionId) {

        try {

            PaymentIntent paymentIntent =
                    stripeClient.v1()
                            .paymentIntents()
                            .retrieve(transactionId);

            String stripeStatus = paymentIntent.getStatus();

            if ("succeeded".equalsIgnoreCase(stripeStatus)) {

                return new PaymentGatewayResult(
                        PaymentGatewayOutcome.SUCCESS,
                        paymentIntent.getId(),
                        null
                );
            }

            if ("canceled".equalsIgnoreCase(stripeStatus)
                    || "requires_payment_method".equalsIgnoreCase(stripeStatus)) {

                String failureReason =
                        paymentIntent.getLastPaymentError() != null
                                ? paymentIntent.getLastPaymentError().getMessage()
                                : "Stripe payment status: " + stripeStatus;

                return new PaymentGatewayResult(
                        PaymentGatewayOutcome.FAILED,
                        paymentIntent.getId(),
                        failureReason
                );
            }

            return new PaymentGatewayResult(
                    PaymentGatewayOutcome.PENDING,
                    paymentIntent.getId(),
                    null
            );

        } catch (StripeException ex) {

            throw new PaymentGatewayException(
                    "Unable to retrieve payment status from Stripe",
                    ex
            );
        }
    }
}