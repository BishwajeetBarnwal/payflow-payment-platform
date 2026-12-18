# PayFlow – Event-Driven Payment Platform

![CI](https://github.com/BishwajeetBarnwal/payflow-payment-platform/actions/workflows/ci.yml/badge.svg)
![Java](https://img.shields.io/badge/Java-21-orange)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.5-brightgreen)
![Kafka](https://img.shields.io/badge/Apache%20Kafka-3.8-black)

A payment platform built as two Spring Boot microservices that talk over Kafka.
It focuses on the problems that make payments hard in production: **duplicate requests,
lost messages, partial failures and concurrent updates to the same account**.

## What it shows

| Problem | How it is solved |
|---|---|
| Client retries a request after a timeout | `Idempotency-Key` header + unique constraint + request hash |
| Payment saved but event never published (dual write) | **Transactional outbox** in the same DB transaction |
| Event delivered twice | **Idempotent consumer** table in the ledger |
| Payment spans two services and two databases | **Choreography saga** with a result event |
| Two payments on the same account at the same time | `SELECT … FOR UPDATE`, locks taken in a fixed order (no deadlocks) |
| Money appearing or disappearing | **Double-entry ledger**: every payment = one DEBIT + one CREDIT, append-only |
| Poison messages | Retry with back-off, then a **dead-letter topic** |

## Architecture

```mermaid
sequenceDiagram
    autonumber
    participant C as Client
    participant P as payment-service
    participant PDB as payments DB
    participant K as Kafka
    participant L as ledger-service
    participant LDB as ledger DB

    C->>P: POST /api/v1/payments (Idempotency-Key)
    P->>PDB: INSERT payment (PENDING) + outbox row [1 transaction]
    P-->>C: 201 Created (PENDING)
    P->>K: OutboxPublisher → payments.requested.v1
    K->>L: PaymentRequestedEvent
    L->>LDB: lock accounts, DEBIT + CREDIT, processed_payments [1 transaction]
    L->>K: ledger.results.v1 (APPROVED / REJECTED)
    K->>P: LedgerResultEvent
    P->>PDB: PENDING → COMPLETED / FAILED
    C->>P: GET /api/v1/payments/{id}
```

```
payflow-payment-platform
├── common-events      # versioned event contracts shared by both services
├── payment-service    # REST API, idempotency, outbox, saga completion   :8081
├── ledger-service     # accounts, double-entry posting, idempotent consumer :8082
├── deploy/k8s         # Deployments + Services with actuator probes
└── docker-compose.yml # Postgres, Kafka (KRaft) and both services
```

## Tech stack

Java 21 · Spring Boot 3.5 · Spring Data JPA · Spring Kafka · PostgreSQL 16 · Flyway ·
Apache Kafka (KRaft) · Micrometer/Prometheus · JUnit 5 · Mockito · Embedded Kafka · Docker · Kubernetes · GitHub Actions · JaCoCo

## Run it

```bash
docker compose up --build
```

Then make a payment (demo accounts are created by a Flyway migration):

```bash
curl -i -X POST localhost:8081/api/v1/payments \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: 7c1e6a2e-demo-1' \
  -d '{"payerAccount":"GB-ACC-001","payeeAccount":"GB-ACC-002","amount":120.00,"currency":"GBP"}'

curl localhost:8081/api/v1/payments/<id>        # PENDING → COMPLETED
curl localhost:8082/api/v1/accounts/GB-ACC-001  # balance 880.00
curl localhost:8082/api/v1/accounts/GB-ACC-001/entries
```

Try the edge cases:

- Send the same request again with the same key → `200 OK`, same payment id, no second debit.
- Same key, different amount → `422 Idempotency key reused`.
- `"amount": 5000` → payment ends as `FAILED` with reason `Insufficient funds`.

More examples are in [`api.http`](api.http).

## Tests

```bash
mvn verify
```

| Test | Type | What it proves |
|---|---|---|
| `PaymentServiceTest` | Unit (Mockito) | idempotent replay, key reuse rejected, duplicate results ignored |
| `PaymentControllerTest` | `@WebMvcTest` | status codes, `Location` header, RFC 9457 problem details |
| `PaymentSagaIntegrationTest` | `@SpringBootTest` + Embedded Kafka + H2 | outbox → Kafka → result → COMPLETED |
| `LedgerServiceTest` | `@DataJpaTest` on Flyway schema | balanced entries, insufficient funds, no double posting |

A JaCoCo coverage report is written to `*/target/site/jacoco/index.html`.

## Design decisions and trade-offs

- **Outbox polling instead of Debezium CDC.** Polling is simple and has no extra infrastructure.
  At higher volume I would switch to Debezium reading the WAL to cut latency and DB load.
- **At-least-once delivery.** Exactly-once across a database and Kafka is not realistic, so every
  consumer is idempotent instead.
- **Choreography instead of an orchestrator.** With two steps, events are enough. With more steps
  (fraud check, FX, notifications) an orchestrator such as Temporal would make the flow easier to follow.
- **Pessimistic locking on accounts.** Hot accounts are serialised, which is correct for balances.
  Very high-volume accounts could move to a sharded or batched posting model.
- **Payment id as the Kafka key.** All events for one payment stay ordered on one partition.

## Possible next steps

- Fraud/limits check as a third saga step
- Outbox via Debezium, schema registry with Avro
- OpenTelemetry tracing across the Kafka hop
- Testcontainers for Postgres and Kafka in CI
