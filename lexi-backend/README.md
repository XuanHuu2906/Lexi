# Lexi Backend (Java / Spring Boot)

Backend REST API của nền tảng học tiếng Anh **Lexi**, được xây dựng lại theo kiến trúc **Modular Monolith** bằng **Java 21 + Spring Boot 4.1.1 + PostgreSQL 17 + Flyway**, tương thích ngược hoàn toàn với contract HTTP/DB của phiên bản NestJS/Prisma cũ và bổ sung các cải tiến về concurrency, transaction safety, runtime AI schema validation, timezone streak và idempotent reminders.

## Công nghệ chính

| Thành phần | Công nghệ |
| --- | --- |
| Ngôn ngữ & Framework | Java 21, Spring Boot 4.1.1 (Web MVC, Security, Data JPA, Validation, Actuator) |
| Cơ sở dữ liệu & Migration | PostgreSQL 17, Flyway (`V1`–`V10`), Hibernate 7 |
| Xác thực & Bảo mật | HS256 JWT + HttpOnly Cookie + Double-submit CSRF (`X-CSRF-Token`) + Refresh Token Rotation & Reuse Detection + Account Lockout |
| AI Platform | Internal `AiGateway` + `DeepSeekAiAdapter` (`RestClient`) + `AiSchemaValidator` (Jakarta Validation + Domain Invariants) + `TwoPhaseAiWorkflow` |
| Speech / Pronunciation | `WavParser` (16 kHz mono 16-bit PCM, ≤ 5 MiB, ≤ 60s) + `AzureSpeechRestAdapter` + LLM text fallback |
| Observability | `X-Request-ID` MDC logging, Spring Actuator liveness/readiness probes, Micrometer AI latency/error metrics, graceful shutdown |
| Kiểm thử | JUnit 5, MockMvc, Testcontainers (PostgreSQL 17), JDK `HttpServer` mock provider |

## Kiến trúc tổng quan

```mermaid
flowchart LR
    Client["Web / iOS Client"] --> Filter["RequestIdFilter + SecurityFilterChain (JWT + CSRF)"]
    Filter --> Controllers["REST Controllers (auth, users, words, grammar, review, quiz, conversation, chat, skills, progress, notifications, admin)"]
    Controllers --> Services["Domain Services + TwoPhaseAiWorkflow"]
    Services --> PG[("PostgreSQL 17 (Flyway V1-V10)")]
    Services --> AiGateway["AiGateway (Provider-independent)"]
    AiGateway --> DeepSeek["DeepSeekAiAdapter / FakeAiGateway"]
    Services --> Speech["PronunciationAssessor (AzureSpeechRestAdapter)"]
```

### AI Two-Phase Workflow (Không giữ DB transaction khi gọi AI)

```mermaid
sequenceDiagram
    participant C as Controller
    participant W as TwoPhaseAiWorkflow
    participant DB as PostgreSQL
    participant AI as AiGateway + AiSchemaValidator

    C->>W: execute(prepare, callAi, finalize)
    W->>DB: Short Tx 1 (read/validate/reserve) & COMMIT
    W->>AI: HTTP call (no DB connection / no lock held)
    AI-->>W: Validated DTO or controlled error (429/502/503/504)
    W->>DB: Short Tx 2 (persist / conditional update) & COMMIT
```

### Reminder Delivery & Idempotency

```mermaid
flowchart TD
    Sched["ReminderScheduler (optional, per minute)"] --> Sweep["ReminderDispatcherService.sweepDueReminders"]
    Sweep --> Win["ReminderWindowEvaluator (Setting.timeZone + 30m backfill)"]
    Win --> Claim["INSERT INTO reminder_deliveries ON CONFLICT (userId, localDate, reminderType) DO NOTHING"]
    Claim -->|Claimed| InApp["Create In-App Notification"]
    InApp --> Push["PushChannel (auto-delete on 404/410)"]
    InApp --> Email["EmailChannel"]
    Push --> Outcome["Record per-channel outcomes"]
    Email --> Outcome
```

## Các module API đã hoàn thiện

| Module | Endpoints chính | Điểm nổi bật |
| --- | --- | --- |
| Health & Probes | `GET /health`, `GET /actuator/health/liveness`, `GET /actuator/health/readiness` | Graceful shutdown (`20s`), Micrometer metrics |
| Auth & Session | `POST /auth/register`, `/login`, `/refresh`, `/logout` | Lockout 5 lần/15m, refresh rotation + reuse detection |
| Users & Settings | `GET /users/me`, `PATCH /users/me/settings`, `DELETE /users/me` | Validate IANA `timeZone`, `CefrLevel`, `TtsVoice` |
| Words & Smart Input | `CRUD /words`, `POST /words/lookup`, `/lookup-batch`, `/verify`, `/quick-add`, `/{id}/examples`, `POST /smart-input/classify` | Guest-public lookup, TOEIC parser & tagging, partial-failure batch |
| Grammar | `CRUD /grammar`, `POST /grammar/preview`, `/{id}/examples` | Ownership enforcement, two-phase example append |
| SRS & Flashcards | `GET /review/due`, `GET /review/flashcards`, `POST /review/answer` | SM-2 thuần, row lock `FOR NO KEY UPDATE`, idempotency key (`V9`) |
| Quiz | `POST /quiz/generate`, `GET /quiz/latest`, `GET /quiz/{id}`, `PATCH /quiz/{id}/progress`, `POST /quiz/submit` | Cycle-safe khi AI lỗi, ẩn đáp án trước `COMPLETED`, chống concurrent submit |
| Conversation & Chat | `POST /conversation/start`, `/{id}/reply`, `/{id}/end`, `GET /conversation`, `CRUD /chat/threads` | Không append nửa turn khi AI lỗi, chống concurrent reply (`409`) |
| AI Skills & Pronunciation | `POST /writing/grade`, `/dictation/generate`, `/dictation/explain`, `/grammar-qa/ask`, `/tutor/ask`, `/context/analyze`, `/pronunciation/score` | WAV header/PCM/duration hardening (`422`), Azure REST + LLM fallback |
| Progress & Gamification | `GET /stats/overview`, `GET /stats/weakness`, `GET /streak`, `GET /badges` | SQL aggregate, `GET /streak` thuần read-only (sửa bug trừ freeze), badge idempotent |
| Notifications & Jobs | `GET /notifications`, `POST/DELETE /notifications/subscribe`, `PATCH /notifications/{id}/read`, `/read-all` | Push SSRF/HTTPS validation, multi-instance idempotent reminders (`V10`) |
| Admin & Audit | `/admin/overview`, `/admin/users/*`, `/admin/words/*` (+ CSV import/export), `/admin/scenarios/*`, `/admin/audit/*` | `@roleAuthorization.isAdmin`, atomic audit (`MANDATORY`), lock revoke ngay lập tức, CSV formula-injection neutralization |

## Cải tiến so với bản NestJS cũ

1. **AI Runtime Schema Validation**: Mọi output JSON từ LLM đều đi qua `AiSchemaValidator` (Jakarta Bean Validation + domain invariants) thay vì tin tưởng `JSON.parse`.
2. **Không giữ DB transaction qua AI call**: `TwoPhaseAiWorkflow` fail-fast nếu bị gọi bên trong transaction đang mở; AI lỗi không làm hỏng `quizzedInCycle` hay append nửa turn hội thoại.
3. **Streak redesign (Activity-driven & Timezone-aware)**: `GET /streak` thuần read-only, không bao giờ trừ `streakFreezes` khi reload trang; streak chỉ cập nhật khi hoàn thành mục tiêu ngày theo `Setting.timeZone`.
4. **Admin Audit Atomicity & Lock**: Mutation và `AuditLog` nằm trong cùng 1 transaction; khóa user lập tức revoke toàn bộ `refresh_tokens` và chặn request JWT kế tiếp.
5. **CSV & Push Hardening**: Chống formula injection khi export CSV; chặn HTTP/localhost/private IP cho Web Push endpoint.

## Chạy cục bộ & Kiểm thử

```bash
# Chạy toàn bộ unit + Testcontainers integration tests (yêu cầu Docker)
./mvnw test

# Đóng gói JAR
./mvnw clean package -DskipTests

# Chạy ứng dụng (mặc định profile dev, port 8080)
./mvnw spring-boot:run
```

## Docker (Production)

```bash
docker build -t lexi-backend:latest .
docker run -p 8080:8080 \
  -e SPRING_PROFILES_ACTIVE=prod \
  -e DATABASE_URL=jdbc:postgresql://host.docker.internal:5432/lexi \
  -e JWT_SECRET=your-at-least-32-byte-secret \
  -e CORS_ORIGIN=https://your-frontend.example \
  -e AI_ADAPTER=deepseek \
  -e AI_API_KEY=your-deepseek-key \
  lexi-backend:latest
```

## Biến môi trường chính

| Biến | Mặc định (`dev`) | Ý nghĩa |
| --- | --- | --- |
| `SPRING_PROFILES_ACTIVE` | `dev` | `dev`, `test`, hoặc `prod` |
| `SERVER_PORT` | `8080` | Cổng HTTP |
| `DATABASE_URL` | `jdbc:postgresql://localhost:5432/lexi` | JDBC URL PostgreSQL |
| `JWT_SECRET` | dev secret | Khóa HS256 (tối thiểu 32 bytes, bắt buộc ở `prod`) |
| `CORS_ORIGIN` | `http://localhost:3001` | Danh sách origin cho phép |
| `AI_ADAPTER` | `fake` (`prod`: `deepseek`) | `fake` hoặc `deepseek` |
| `AI_API_KEY` | `fake-dev-key` | API key DeepSeek |
| `AZURE_SPEECH_KEY` / `AZURE_SPEECH_REGION` | *(trống)* | Bật Azure Speech Pronunciation Assessment |
| `REMINDERS_ENABLED` | `false` | Bật scheduler nhắc học tự động mỗi phút |
| `REMINDER_BACKFILL_MINUTES` | `30` | Cửa sổ bù lịch nhắc sau downtime |
