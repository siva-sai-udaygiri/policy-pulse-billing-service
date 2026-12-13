# Policy Pulse Billing

Java 21 / Spring Boot 4.1.1 owns premium payments and its PostgreSQL database. REST runs on port 8081. Kafka is the asynchronous boundary; no other service reads Billing tables.

Run `mvn verify` with Java 21 and Docker for the PostgreSQL integration tests. Build with `docker build -t policy-pulse-billing .`.

Configure `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `KAFKA_BOOTSTRAP_SERVERS`, `REDIS_HOST`, and `REDIS_PORT`. Default gateway is `sandbox`, which simulates successful payments without charging anyone. Production must explicitly set `BILLING_GATEWAY_PROVIDER=stripe`, `STRIPE_SECRET_KEY`, and `STRIPE_WEBHOOK_SECRET`. The Stripe adapter validates webhook signatures. Supply real payment method tokens only to Stripe environments; never send raw card numbers.

REST: `POST /api/payments` requires `Idempotency-Key` and `{policyId,amount,dueDate}`. `GET /api/payments?policyId=...` lists payments; `GET /api/payments/{id}` retrieves one. `POST /api/payments/{id}/process` accepts `{paymentMethodId}`. `POST /api/payments/{id}/retry` moves FAILED back to PENDING. JWT authentication protects payment APIs. ADMIN/BILLING_MANAGER can create/process/retry payments; the manual status endpoint requires ADMIN. All five staff roles can read payments.

Payment creation and state changes commit the payment and outbox event atomically. The scheduler claims due rows with PostgreSQL `FOR UPDATE SKIP LOCKED`, sends Kafka with broker acknowledgement, and marks PUBLISHED. Failures have exponential backoff capped at five minutes and a configurable attempt limit, then become FAILED. Invalid JSON consumes the same retry budget without blocking following rows. A successful Kafka send followed by a failed DB commit can publish again with the same eventId; consumers MUST deduplicate it. For a reviewed replay, reset a FAILED row to PENDING and set next_attempt_at to now while preserving event_id. Do not generate a new event ID.

Topic: `BILLING_PAYMENT_TOPIC` defaults to `payment-events`. Schema v1:

```json
{"eventId":"UUID","eventType":"payment.paid","eventVersion":1,"aggregateType":"PAYMENT","aggregateId":10,"occurredAt":"ISO-8601","payload":{"paymentId":10,"policyId":1,"status":"PAID"}}
```

Types: `payment.created`, `payment.paid`, `payment.failed`. Gateway failures from both webhooks and reconciliation produce failure events. Repeated final callbacks are ignored and old failure callbacks cannot downgrade PAID. V7 adds retry scheduling without modifying applied migrations.

Redis reconciliation uses an expiring owner-token lock and conditional release. Payment optimistic locking and callback state checks protect concurrent completion. Schedulers can be disabled with `billing.kafka.outbox-enabled=false` and `billing.reconciliation.enabled=false` for isolated tests. Configure TLS/authentication at the deployment boundary; the local stack is a development environment.

Local cross-service Compose and smoke checks are in the sibling Notification repository under `deploy/local`.

Configure `OIDC_ISSUER`, `OIDC_JWK_SET_URI` and exact `CORS_ALLOWED_ORIGINS`. `POST /api/webhooks/stripe` uses Stripe signature verification independently of user JWTs and fails closed when its webhook secret is missing. Metrics require ADMIN or the monitoring machine role. The [application security guide](../policy-pulse-notification-service/docs/SECURITY.md) documents roles, Keycloak initialization, and the staff-wide data model; the [verification report](../policy-pulse-notification-service/docs/SECURITY-VERIFICATION-2026-10-29.md) separates test and runtime evidence.
