# Policy Pulse — Billing Service

Policy Pulse Billing Service is a Java and Spring Boot microservice responsible for insurance premium management, payment processing, Stripe integration, payment reconciliation, and reliable event publishing.

The service implements distributed backend engineering concepts including transactional outbox, optimistic locking, distributed locking, event idempotency, exponential backoff, asynchronous communication, and role-based security.

It operates as part of the Policy Pulse insurance management platform, consisting of four independently maintained backend microservices and a React frontend.

## Technology Stack

| Category | Technology |
|---|---|
| Programming Language | Java 21 |
| Backend Framework | Spring Boot 4.1.1 |
| REST APIs | Spring Web |
| Database | PostgreSQL |
| Persistence | Spring Data JPA, Hibernate |
| Database Migration | Flyway |
| Payment Gateway | Stripe, Sandbox Gateway |
| Event Streaming | Apache Kafka |
| Distributed Locking | Redis |
| Authentication | Keycloak, OAuth2, JWT |
| Authorization | Spring Security, RBAC |
| Reliability Pattern | Transactional Outbox |
| Concurrency Control | Optimistic Locking, PostgreSQL Row Locking |
| Testing | PostgreSQL Integration Testing, Docker |
| Containerization | Docker |
| Build Tool | Maven |
| Version Control | Git, GitHub |

## Overall Microservices Architecture

```mermaid
flowchart TD
    U[User] --> UI[React TypeScript UI]
    UI --> G[Vite Proxy / Nginx]

    G -->|REST| P[Policy Service]
    G -->|GraphQL| C[Customer Service]
    G -->|REST| B[Billing Service]
    G -->|REST| N[Notification Service]

    P --> PDB[(Policy Database)]
    C --> CDB[(Customer Database)]
    B --> BDB[(Billing Database)]
    N --> NDB[(Notification Database)]

    P --> S3[Amazon S3]
    B -->|Payment Requests| S[Stripe]
    S -->|Signed Webhooks| B

    B --> R[(Redis)]

    P -->|Document Events| K[Apache Kafka]
    B -->|Payment Events| K
    K -->|Consume Billing Events| N

    N -->|GraphQL| C
    GC[gRPC Client / grpcurl] -->|gRPC| N
```

Each microservice owns its database and business responsibilities. No other service directly accesses Billing Service database tables.

Kafka serves as the asynchronous communication boundary between Billing Service and downstream consumers.

## Billing Service Internal Architecture

```mermaid
flowchart TD
    Client[React UI / API Client] --> Security[Spring Security]
    Security --> Controller[Premium Payment Controller]
    Controller --> Service[Premium Payment Service]

    Service --> Repository[Premium Payment Repository]
    Repository --> DB[(PostgreSQL)]

    Service --> Gateway[Payment Gateway Client]
    Gateway --> StripeClient[Stripe Gateway Client]
    Gateway --> Sandbox[Sandbox Gateway Client]
    StripeClient --> Stripe[Stripe API]

    Stripe -->|Signed Webhooks| Webhook[Stripe Webhook Controller]
    Webhook --> Service

    Service --> Outbox[Outbox Event Service]
    Outbox --> DB

    Publisher[Outbox Publisher] --> DB
    Publisher -->|Broker Acknowledgement| Kafka[Apache Kafka]

    Scheduler[Reconciliation Scheduler] --> Redis[(Redis Lock)]
    Scheduler --> Gateway
    Scheduler --> Service
```

## Core Features

### Premium Payment Management

- Create insurance premium payments.
- Retrieve payments by payment ID or policy ID.
- Manage payment amounts and due dates.
- Process premium payments through a payment gateway.
- Track payment status and gateway transaction identifiers.
- Retry failed payments.
- Support payment creation idempotency.
- Protect concurrent payment updates through optimistic locking.

### Stripe Integration

- Stripe payment gateway integration.
- Payment Intent processing.
- Payment method token support.
- Gateway transaction tracking.
- Asynchronous webhook processing.
- Stripe webhook signature verification.
- Payment failure handling.
- Sandbox gateway for safe local development.

### Payment Reconciliation

- Scheduled reconciliation of pending payments.
- Retrieve payment outcomes from the gateway.
- Synchronize applicable payment states.
- Redis-based distributed locking.
- Expiring lock ownership.
- Conditional lock release.
- Protection against inappropriate concurrent completion.

### Event-Driven Architecture

- Transactional outbox persistence.
- Kafka payment-event publishing.
- Broker acknowledgement handling.
- Exponential retry backoff.
- Configurable publishing attempt limits.
- Failed-event handling and controlled replay.
- Versioned event schemas.
- Event identity preservation.

## Payment Lifecycle

```mermaid
stateDiagram-v2
    [*] --> PENDING: Create payment
    PENDING --> PAID: Payment succeeds
    PENDING --> FAILED: Payment fails
    FAILED --> PENDING: Retry payment
    PAID --> [*]
```

| Status | Description |
|---|---|
| PENDING | Payment is awaiting processing or a final gateway outcome |
| PAID | Payment has been successfully completed |
| FAILED | Payment collection has failed |

A failed payment can be prepared for another collection attempt. Repeated final callbacks are ignored, and old failure callbacks cannot downgrade a completed PAID payment.

## REST API Endpoints

Base URL: `http://localhost:8081`

| HTTP Method | Endpoint | Description |
|---|---|---|
| POST | `/api/payments` | Create a premium payment |
| GET | `/api/payments?policyId=1` | Retrieve payments associated with a policy |
| GET | `/api/payments/{id}` | Retrieve an individual payment |
| POST | `/api/payments/{id}/process` | Process a payment |
| POST | `/api/payments/{id}/retry` | Move a failed payment back to PENDING |
| POST | `/api/webhooks/stripe` | Receive Stripe webhook notifications |

Payment APIs require JWT authentication.

The service also supports an administrative payment status operation restricted to ADMIN users.

## Sample API Requests

### Create a Premium Payment

```http
POST /api/payments
Content-Type: application/json
Authorization: Bearer <access-token>
Idempotency-Key: premium-payment-1001
```

```json
{
  "policyId": 1,
  "amount": 750.00,
  "dueDate": "2027-01-15"
}
```

The Idempotency-Key header is required to support idempotent payment creation.

### Retrieve Payments by Policy

```http
GET /api/payments?policyId=1
Authorization: Bearer <access-token>
```

### Retrieve an Individual Payment

```http
GET /api/payments/10
Authorization: Bearer <access-token>
```

### Process a Payment

```http
POST /api/payments/10/process
Content-Type: application/json
Authorization: Bearer <access-token>
```

```json
{
  "paymentMethodId": "pm_card_visa"
}
```

Use payment method tokens appropriate for the configured gateway environment. Never submit raw card numbers.

### Retry a Failed Payment

```http
POST /api/payments/10/retry
Authorization: Bearer <access-token>
```

This operation prepares a failed payment for another collection attempt by transitioning its status from FAILED to PENDING.

## Payment Processing Workflow

```mermaid
sequenceDiagram
    participant UI as React UI
    participant B as Billing Service
    participant DB as PostgreSQL
    participant G as Payment Gateway

    UI->>B: Create payment with idempotency key
    B->>DB: Persist payment and outbox event
    B-->>UI: Return payment details

    UI->>B: Process payment
    B->>G: Submit payment request
    G-->>B: Return payment outcome
    B->>DB: Persist payment state
    B-->>UI: Return payment response

    opt Asynchronous Stripe callback
        G->>B: Send signed webhook
        B->>B: Verify signature and callback state
        B->>DB: Persist applicable payment update
    end
```

The payment gateway can return a successful, failed, or pending outcome.

Stripe webhooks and scheduled reconciliation provide additional mechanisms for processing asynchronous payment results.

## Transactional Outbox Pattern

Payment creation and applicable payment state changes persist both the payment record and its corresponding outbox event within the same database transaction.

This avoids relying on a direct database write followed by an independent Kafka publish operation.

```mermaid
flowchart TD
    A[Payment Operation] --> T[Database Transaction]
    T --> P[(Payment Record)]
    T --> O[(Outbox Event)]

    O --> S[Scheduled Publisher]
    S --> L[FOR UPDATE SKIP LOCKED]
    L --> K[Publish to Kafka]
    K --> R{Broker Acknowledgement}

    R -->|Success| PUB[Mark PUBLISHED]
    R -->|Failure| RETRY[Schedule Retry]

    RETRY --> LIMIT{Attempt Limit Reached?}
    LIMIT -->|No| O
    LIMIT -->|Yes| FAILED[Mark FAILED]
```

### Outbox Event Lifecycle

| Status | Description |
|---|---|
| PENDING | Event is awaiting publication |
| PUBLISHED | Kafka publication has been acknowledged |
| FAILED | The configured publishing attempt limit has been reached |

### PostgreSQL Row Locking

The scheduled outbox publisher uses:

```sql
FOR UPDATE SKIP LOCKED
```

This allows concurrent publishers to claim available rows without waiting for rows already locked by another transaction.

### Publishing Reliability

- Kafka publication waits for broker acknowledgement.
- Successful publication updates the outbox status to PUBLISHED.
- Failed publication schedules another attempt.
- Retry delays increase using exponential backoff.
- Backoff is capped at five minutes.
- The publishing attempt limit is configurable.
- Invalid JSON consumes the same retry budget without blocking subsequent rows.

### Event Delivery Guarantees

The transactional outbox does not provide exactly-once delivery.

A Kafka publication can succeed while the subsequent database commit fails. In that situation, the event may be published again.

The same event ID must be preserved, and downstream consumers must deduplicate events using that identifier.

## Failed Event Replay

A failed outbox event can be replayed after investigation and approval.

The reviewed replay procedure must:

1. Reset the event status to PENDING.
2. Set `next_attempt_at` to the current time.
3. Preserve the original `event_id`.
4. Allow the scheduled publisher to retry the event.

A new event ID must not be generated for the replay because downstream consumers rely on the original identifier for deduplication.

Flyway migration V7 introduces retry scheduling without modifying previously applied migrations.

## Kafka Event Architecture

Default Kafka topic:

```text
payment-events
```

The topic can be configured through:

```text
BILLING_PAYMENT_TOPIC
```

### Supported Events

| Event Type | Description |
|---|---|
| `payment.created` | A new premium payment has been registered |
| `payment.paid` | Premium payment has successfully completed |
| `payment.failed` | Premium payment has failed |

Gateway failures originating from webhooks and reconciliation also produce failure events.

### Event Schema — Version 1

```json
{
  "eventId": "UUID",
  "eventType": "payment.paid",
  "eventVersion": 1,
  "aggregateType": "PAYMENT",
  "aggregateId": 10,
  "occurredAt": "ISO-8601",
  "payload": {
    "paymentId": 10,
    "policyId": 1,
    "status": "PAID"
  }
}
```

### Event Envelope

| Field | Purpose |
|---|---|
| `eventId` | Unique event identity used for deduplication |
| `eventType` | Identifies the business event |
| `eventVersion` | Supports event schema versioning |
| `aggregateType` | Identifies the business aggregate |
| `aggregateId` | Identifies the payment record |
| `occurredAt` | Records the event occurrence time |
| `payload` | Contains business-specific event data |

## Event-Driven Notification Workflow

```mermaid
sequenceDiagram
    participant B as Billing Service
    participant DB as PostgreSQL
    participant K as Kafka
    participant N as Notification Service
    participant C as Customer Service

    B->>DB: Commit payment and outbox event
    B->>K: Publish payment event
    K-->>B: Broker acknowledgement
    B->>DB: Mark event PUBLISHED

    K->>N: Deliver payment event
    N->>C: Retrieve customer preferences via GraphQL
    C-->>N: Return customer information
    N->>N: Process notification delivery
```

Notification Service independently consumes billing events and retrieves customer information through Customer Service.

No cross-service database access is required.

## Redis Distributed Locking and Reconciliation

Payment reconciliation uses an expiring Redis lock to coordinate scheduled processing across Billing Service instances.

```mermaid
flowchart TD
    A[Reconciliation Scheduler] --> B[Acquire Redis Lock]
    B --> C{Lock Acquired?}
    C -->|No| D[Skip Execution]
    C -->|Yes| E[Identify Pending Payments]
    E --> F[Query Gateway]
    F --> G[Evaluate Payment Outcome]
    G --> H[Apply Valid State Update]
    H --> I[Conditionally Release Lock]
```

### Locking Design

- Expiring distributed lock.
- Unique owner token.
- Conditional lock release.
- Scheduled reconciliation.
- Optimistic locking for payment records.
- Callback state validation.

The owner token ensures that an application instance does not release a lock owned by another instance.

Lock expiration helps recovery if the application stops before releasing its lock.

## Security Architecture

```mermaid
flowchart TD
    U[User] --> UI[React Application]
    UI <-->|Authentication| KC[Keycloak]
    UI -->|Bearer JWT| API[Billing REST APIs]

    API --> SS[Spring Security]
    SS --> JWT[JWT Validation]
    JWT --> RBAC[Role-Based Authorization]
    RBAC --> B[Payment Service]

    S[Stripe] -->|Signed Webhook| W[Webhook Endpoint]
    W --> V[Signature Verification]
    V --> B
```

### Authentication and Authorization

- OAuth2 resource-server authentication.
- JWT validation.
- Role-based access control.
- Protected payment APIs.
- Configurable OpenID Connect integration.
- Configurable CORS origins.
- Restricted monitoring endpoints.

### Role-Based Access

| Operation | Authorized Roles |
|---|---|
| Read payments | All five configured staff roles |
| Create payment | ADMIN, BILLING_MANAGER |
| Process payment | ADMIN, BILLING_MANAGER |
| Retry payment | ADMIN, BILLING_MANAGER |
| Manual status update | ADMIN |
| Metrics | ADMIN or monitoring machine role |

### Stripe Webhook Security

The Stripe webhook endpoint uses Stripe signature verification independently of end-user JWT authentication.

The endpoint fails closed when its webhook secret is missing.

This prevents unsigned or unverifiable webhook requests from being accepted.

## Application Configuration

| Environment Variable | Purpose |
|---|---|
| `DB_URL` | PostgreSQL connection URL |
| `DB_USERNAME` | Database username |
| `DB_PASSWORD` | Database password |
| `KAFKA_BOOTSTRAP_SERVERS` | Kafka broker addresses |
| `REDIS_HOST` | Redis hostname |
| `REDIS_PORT` | Redis port |
| `BILLING_GATEWAY_PROVIDER` | Select sandbox or Stripe gateway |
| `STRIPE_SECRET_KEY` | Stripe API secret |
| `STRIPE_WEBHOOK_SECRET` | Stripe webhook signature verification secret |
| `BILLING_PAYMENT_TOPIC` | Kafka payment-event topic |
| `OIDC_ISSUER` | OpenID Connect issuer |
| `OIDC_JWK_SET_URI` | JWT verification key-set URL |
| `CORS_ALLOWED_ORIGINS` | Exact permitted frontend origins |

Never commit production credentials or secret keys.

## Payment Gateway Configuration

### Sandbox Gateway

The default gateway is `sandbox`.

It simulates successful payments without making actual financial transactions and is suitable for local development and controlled testing.

### Stripe Gateway

To enable Stripe explicitly, configure:

```text
BILLING_GATEWAY_PROVIDER=stripe
STRIPE_SECRET_KEY=<your-stripe-secret>
STRIPE_WEBHOOK_SECRET=<your-webhook-secret>
```

Use Stripe test-mode credentials during development.

Production payment processing requires secure credential management, valid payment method tokens, and appropriately configured infrastructure.

## Getting Started

### Prerequisites

- Java 21
- Maven
- Docker
- PostgreSQL
- Apache Kafka
- Redis
- Configured authentication infrastructure
- Stripe credentials when using the Stripe gateway

### Clone the Repository

```bash
git clone https://github.com/siva-sai-udaygiri/policy-pulse-billing-service.git

cd policy-pulse-billing-service
```

### Run the Application

```bash
mvn spring-boot:run
```

Default application port:

```text
8081
```

## Testing and Verification

Run the complete Maven verification lifecycle:

```bash
mvn verify
```

Java 21 and Docker are required for the PostgreSQL integration tests.

The testing strategy supports verification of:

- Payment business logic.
- PostgreSQL persistence.
- Payment status transitions.
- Webhook processing.
- Transactional outbox behavior.
- Publishing failures and retries.
- Security and authorization.
- Payment reconciliation.

### Isolated Testing Configuration

Background schedulers can be disabled using:

```properties
billing.kafka.outbox-enabled=false
billing.reconciliation.enabled=false
```

This allows isolated tests to execute without interference from scheduled background processing.

## Docker

Build the Billing Service container image:

```bash
docker build -t policy-pulse-billing .
```

Containerized execution requires access to the configured database, Kafka brokers, Redis instance, and authentication infrastructure.

Stripe configuration is required only when the Stripe payment gateway is enabled.

## Local Microservices Environment

The shared Docker Compose environment and cross-service smoke checks are maintained in the Notification Service repository:

[Local Deployment and Smoke Tests](https://github.com/siva-sai-udaygiri/policy-pulse-notification-service/tree/master/deploy/local)

Additional platform documentation:

- [Application Security Guide](https://github.com/siva-sai-udaygiri/policy-pulse-notification-service/blob/master/docs/SECURITY.md)
- [Security Verification Report — October 29, 2026](https://github.com/siva-sai-udaygiri/policy-pulse-notification-service/blob/master/docs/SECURITY-VERIFICATION-2026-10-29.md)

The verification report distinguishes automated test evidence from runtime verification.

## Distributed Systems Engineering Concepts

| Concept | Application |
|---|---|
| Idempotency | Payment creation and event identity |
| Transactional Outbox | Atomic payment and event persistence |
| Event-Driven Architecture | Asynchronous Kafka communication |
| Distributed Locking | Redis-based reconciliation coordination |
| Optimistic Locking | Concurrent payment state protection |
| Pessimistic Row Locking | Concurrent outbox event claiming |
| Exponential Backoff | Temporary publication failure recovery |
| Event Versioning | Versioned Kafka event contracts |
| Event Deduplication | Safe handling of repeated event delivery |
| Event Replay | Controlled recovery of failed outbox events |
| Webhooks | Asynchronous Stripe payment notifications |
| Reconciliation | Synchronizing applicable payment states |
| Role-Based Access Control | Restricting sensitive financial operations |
| Database Migration | Version-controlled schema evolution |

## Related Microservices

| Component | Responsibility | Repository |
|---|---|---|
| Policy Service | Insurance policies and S3 document management | [GitHub](https://github.com/siva-sai-udaygiri/policy-pulse-api) |
| Customer Service | Customer profiles, preferences and GraphQL | [GitHub](https://github.com/siva-sai-udaygiri/policy-pulse-customer-service) |
| Billing Service | Premium payments, Stripe and transactional outbox | [GitHub](https://github.com/siva-sai-udaygiri/policy-pulse-billing-service) |
| Notification Service | Kafka consumption, gRPC and notification delivery | [GitHub](https://github.com/siva-sai-udaygiri/policy-pulse-notification-service) |
| React UI | Insurance management frontend | [GitHub](https://github.com/siva-sai-udaygiri/policy-pulse-ui) |

REST, GraphQL, Kafka and gRPC serve different communication requirements throughout the platform.

gRPC is exposed by Notification Service rather than directly by Billing Service.

## Production Readiness Considerations

The local cross-service stack is intended for development and verification.

Before production deployment, additional considerations include:

- TLS and secure infrastructure authentication.
- Production-grade credential management.
- Payment-attempt idempotency verification.
- Delayed and out-of-order webhook handling.
- Concurrent payment processing.
- Dependency and container vulnerability remediation.
- Distributed tracing and monitoring.
- Kafka and Redis failure recovery.
- Load and performance testing.
- Database backup and disaster recovery.

## Project Objective

Policy Pulse Billing Service demonstrates enterprise backend engineering through financial payment processing, distributed microservices, transactional consistency, asynchronous messaging, concurrency control, security, failure recovery, and automated testing.

The project is maintained for hands-on software engineering practice and portfolio development.
