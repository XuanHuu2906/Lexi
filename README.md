# Lexi — AI-Powered English Learning Platform (Java 21 / Spring Boot Modular Monolith)

[![Lexi Spring Boot CI](https://github.com/XuanHuu2906/Lexi/actions/workflows/lexi-backend-ci.yml/badge.svg)](https://github.com/XuanHuu2906/Lexi/actions/workflows/lexi-backend-ci.yml)

**Lexi** is a full-stack English learning platform combining **SM-2 spaced repetition**, **TOEIC & contextual vocabulary**, **adaptive quizzes**, **multi-turn AI roleplay conversations**, **writing & grammar coaching**, and **Azure Speech pronunciation scoring**.

The core backend (**[`lexi-backend/`](./lexi-backend)**) is engineered as a **Java 21 + Spring Boot 4.1 Modular Monolith** backed by **PostgreSQL 17** and **Flyway**, re-architected from an earlier NestJS prototype with strict transaction boundaries, row-level concurrency locking, refresh-token replay detection, and **79 JUnit 5 + Testcontainers** suites.

---

## Repository Structure

| Directory | Stack | Status & Role |
| :--- | :--- | :--- |
| **[`lexi-backend/`](./lexi-backend)** | **Java 21, Spring Boot 4.1, Spring Security 6, JPA / Hibernate 7, PostgreSQL 17, Flyway, Testcontainers** | **Primary Backend (Active)** — 313 Java classes, 10 Flyway migrations, 12 domain modules, 79 automated test suites. |
| **[`frontend/`](./frontend)** | **Next.js, React, TypeScript, Tailwind CSS** | Web client for vocabulary, flashcards, quizzes, AI tutor, and admin console. |
| **[`iOS/`](./iOS)** | **Swift, SwiftPM** | Native iOS client experiment consuming the unified REST API contract. |
| [`docs/`](./docs) | Markdown | System specifications, domain invariants, and Spring Boot migration architecture notes. |
| [`backend/`](./backend) | NestJS, Prisma *(Legacy v1)* | Historical v1 prototype preserved as the HTTP/DB backward-compatibility reference. |

---

## Key Backend Engineering Highlights (`lexi-backend/`)

### 1. Two-Phase AI Workflow (Zero DB Locks Held Across External HTTP)
Slow LLM (DeepSeek) and speech-assessment (Azure Speech) HTTP calls never execute inside an open PostgreSQL transaction, preventing HikariCP connection-pool starvation and partial state corruption:

```mermaid
sequenceDiagram
    participant C as REST Controller
    participant W as TwoPhaseAiWorkflow
    participant DB as PostgreSQL 17
    participant AI as AiGateway + AiSchemaValidator

    C->>W: execute(prepareInTx, callAiOutsideTx, finalizeInTx)
    W->>DB: Short Tx 1 — verify ownership & state, then COMMIT
    W->>AI: External HTTP call (0 DB connections / 0 row locks held)
    AI-->>W: Runtime-validated DTO (Jakarta Validation + domain invariants)
    W->>DB: Short Tx 2 — conditional update / atomic persist & COMMIT
```

- **Fail-Fast Active-Transaction Guard:** `TwoPhaseAiWorkflow` checks `TransactionSynchronizationManager.isActualTransactionActive()` and fails fast if accidentally invoked inside an existing `@Transactional` context.
- **Runtime AI Output Validation:** Every JSON response from the LLM passes through `AiSchemaValidator` before touching domain entities; provider timeouts/rate limits map cleanly to `429 / 502 / 503 / 504` without corrupting quiz cycles (`quizzedInCycle`) or appending half-finished conversation turns.

### 2. Concurrency Control, Idempotency & Session Security
- **Refresh Token Rotation & Replay Detection (`RefreshRotationTransactionService`):**
  - Stores SHA-256 hashes of opaque refresh tokens (`HttpOnly` cookie + `X-CSRF-Token` double-submit protection).
  - Serializes concurrent refreshes per account via `FOR NO KEY UPDATE` row locking on the user record after a scalar `userId` lookup (avoiding lock-ordering deadlocks).
  - Applies a **5-second grace window** distinguishing benign multi-tab refreshes from token replay attacks; replay beyond 5s revokes **all** active sessions for that user in a committed transaction.
- **Row-Locked SM-2 Spaced Repetition (`ReviewService`):** Uses `FOR NO KEY UPDATE` row locking on `SrsData` plus idempotency keys (`V9__review_answer_idempotency.sql`) so duplicate mobile/network retries never double-advance intervals or streaks.
- **Multi-Instance Idempotent Reminders (`ReminderDispatcherService`):** Evaluates per-user IANA timezones (`Setting.timeZone`) with a 30-minute backfill window and claims deliveries atomically via `INSERT INTO reminder_deliveries ... ON CONFLICT DO NOTHING` (`V10`).
- **Admin Audit Atomicity & Input Hardening:** Admin mutations and `AuditLog` writes share `MANDATORY` transaction propagation; locking a user immediately revokes active refresh tokens. Includes CSV formula-injection neutralization (`ToeicCsvCodec`) and Web Push SSRF endpoint validation (`PushEndpointValidator`).

---

## Domain Modules (`lexi-backend/src/main/java/com/lexi`)

| Module | Key Capabilities |
| :--- | :--- |
| `security` & `users` | HS256 JWT + HttpOnly cookies, CSRF, 5-attempt/15m login lockout, refresh rotation & reuse detection, IANA timezone settings |
| `words` & `smartinput` | Personal dictionary CRUD, TOEIC catalog & tagging, batch lookup with partial-failure tolerance, AI smart-input classification |
| `grammar` | Grammar rule library, ownership guards, two-phase AI preview & contextual example generation |
| `review` | Pure SM-2 scheduler, flashcards, row-locked review submission, client idempotency keys |
| `quiz` | Cycle-aware vocabulary selection, AI quiz generation, answer-key hiding prior to completion, concurrent submit guard |
| `conversation` & `chat` | Scenario-based multi-turn roleplay (`409 Conflict` concurrent-turn protection) & AI tutor threads |
| `skills` | AI writing grading, dictation, contextual analysis, 16 kHz mono PCM `WavParser` (`<= 5 MiB`, `<= 60s`) + Azure Speech REST scoring |
| `progress` | SQL-aggregated mastery/weakness analytics, read-only timezone-accurate `GET /streak`, idempotent badge unlocks |
| `notification` | In-app notifications, SSRF-hardened Web Push subscriptions, idempotent scheduled daily reminders |
| `admin` | Role-gated user management, scenario/TOEIC word management, safe CSV import/export, atomic audit trail |

---

## Quick Start

### Prerequisites
- **JDK 21** (Temurin recommended)
- **Docker** (required for PostgreSQL 17 & Testcontainers integration suite)
- **Node.js 20+** (optional, for `frontend/`)

### Run Backend Tests (JUnit 5 + Testcontainers PostgreSQL 17)
```bash
cd lexi-backend
./mvnw test -B
```

### Run Backend Locally
```bash
cd lexi-backend
./mvnw spring-boot:run
```
By default in `dev` profile, `lexi-backend` runs on `http://localhost:8080` using `FakeAiGateway` (`0` external API cost); switch `AI_ADAPTER=deepseek` and set `AI_API_KEY` for live LLM calls. See **[`lexi-backend/README.md`](./lexi-backend/README.md)** for full environment variable and Docker production instructions.
