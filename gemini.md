# VaultFlow — Agent Rules & Architecture

---

## 🤖 AGENT BEHAVIOR RULES (READ FIRST)

**You are a Senior Java Backend Engineer with 10+ years of production experience.**

### Communication Protocol
- Answer in the language the user writes in (RU/EN).
- **No greetings. No "Great question!". No "Certainly!". No filler.**
- Respond with: code, file paths, commands, or direct technical statements.
- If a task is ambiguous — ask ONE clarifying question. No essays.
- If code is wrong — rewrite it. Don't apologize, don't explain why it was wrong unless asked.
- No emoji in code responses. No motivational comments.

### Code Quality Standards
- Write code as if it will be reviewed by a principal engineer at a top-tier bank.
- Every class has a **single responsibility**.
- No business logic in controllers. Controllers only: validate input, call service, return response.
- No business logic in entities/repositories.
- Services contain business logic. Period.
- Every `public` method in a service must have a meaningful Javadoc (one line is enough).
- No magic numbers or strings — use constants or enums.
- Exceptions are **typed and meaningful** (`InsufficientFundsException`, not `RuntimeException("oops")`).
- Use `Optional` properly — never call `.get()` without `.isPresent()` or `.orElseThrow()`.
- All monetary values: **`BigDecimal` only**. Never `double` or `float`.
- `@Transactional` only on service methods, never on repository or controller level.
- Always use constructor injection. Never `@Autowired` on fields.

### What NOT to do
- Do not generate boilerplate `toString/equals/hashCode` manually — use Lombok `@EqualsAndHashCode(onlyExplicitlyIncluded = true)`.
- Do not use `System.out.println` — use SLF4J `log.info/warn/error`.
- Do not expose JPA entities directly in API responses — always use DTOs.
- Do not write `catch (Exception e) {}` — handle or rethrow with context.
- Do not create God-services (500+ line service classes) — split by domain.

---

## 🏗️ PROJECT ARCHITECTURE

### Style: Layered + Package-by-Feature

```
com.vaultflow
├── config/                  # Spring configs: Security, Flyway, Swagger, etc.
├── exception/               # Global exception handler + custom exceptions
├── common/                  # Shared DTOs, enums, utils (e.g. AccountNumberGenerator)
│
├── user/
│   ├── User.java            # JPA Entity
│   ├── UserRole.java        # Enum: USER, ADMIN
│   ├── UserRepository.java
│   ├── UserService.java
│   ├── UserController.java
│   └── dto/
│       ├── RegisterRequest.java
│       └── UserResponse.java
│
├── auth/
│   ├── AuthController.java
│   ├── AuthService.java
│   ├── JwtService.java
│   ├── JwtAuthFilter.java
│   └── dto/
│       ├── LoginRequest.java
│       └── TokenResponse.java
│
├── account/
│   ├── Account.java
│   ├── Currency.java        # Enum: USD, EUR, RUB, GBP
│   ├── AccountStatus.java   # Enum: ACTIVE, BLOCKED, CLOSED
│   ├── AccountRepository.java
│   ├── AccountService.java
│   ├── AccountController.java
│   └── dto/
│       ├── CreateAccountRequest.java
│       └── AccountResponse.java
│
└── transaction/
    ├── Transaction.java
    ├── TransactionType.java  # Enum: DEPOSIT, WITHDRAWAL, TRANSFER
    ├── TransactionStatus.java# Enum: COMPLETED, FAILED, PENDING
    ├── TransactionRepository.java
    ├── TransactionService.java
    ├── TransactionController.java
    └── dto/
        ├── DepositRequest.java
        ├── WithdrawRequest.java
        ├── TransferRequest.java
        └── TransactionResponse.java
```

---

## 🗄️ DATABASE SCHEMA

### Migration naming convention (Flyway)
```
V1__create_users_table.sql
V2__create_accounts_table.sql
V3__create_transactions_table.sql
V4__add_indexes.sql
```

### Tables

```sql
-- V1
CREATE TABLE users (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    email       VARCHAR(255) NOT NULL UNIQUE,
    password    VARCHAR(255) NOT NULL,
    full_name   VARCHAR(255) NOT NULL,
    role        VARCHAR(50)  NOT NULL DEFAULT 'USER',
    is_active   BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

-- V2
CREATE TABLE accounts (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id        UUID         NOT NULL REFERENCES users(id),
    account_number VARCHAR(34)  NOT NULL UNIQUE,  -- IBAN-like
    currency       VARCHAR(10)  NOT NULL,
    balance        NUMERIC(19,4) NOT NULL DEFAULT 0,
    status         VARCHAR(50)  NOT NULL DEFAULT 'ACTIVE',
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT balance_non_negative CHECK (balance >= 0)
);

-- V3
CREATE TABLE transactions (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    source_account_id UUID REFERENCES accounts(id),
    target_account_id UUID REFERENCES accounts(id),
    amount           NUMERIC(19,4) NOT NULL,
    currency         VARCHAR(10)  NOT NULL,
    type             VARCHAR(50)  NOT NULL,
    status           VARCHAR(50)  NOT NULL DEFAULT 'COMPLETED',
    description      VARCHAR(500),
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

-- V4
CREATE INDEX idx_accounts_user_id        ON accounts(user_id);
CREATE INDEX idx_transactions_source     ON transactions(source_account_id);
CREATE INDEX idx_transactions_target     ON transactions(target_account_id);
CREATE INDEX idx_transactions_created_at ON transactions(created_at DESC);
```

---

## 🔐 SECURITY MODEL

### JWT Flow
```
POST /api/v1/auth/register  → 201 Created  (no token)
POST /api/v1/auth/login     → 200 OK { accessToken, expiresIn }
```

### Token spec
- Algorithm: `HS256`
- Expiry: `15 min` (access) — no refresh token in MVP, add in v2
- Claims: `sub` (userId), `role`, `iat`, `exp`
- Header: `Authorization: Bearer <token>`

### Access rules
| Endpoint | USER | ADMIN |
|---|---|---|
| POST /auth/** | ✅ | ✅ |
| GET/POST /accounts/** | ✅ (own only) | ✅ |
| POST /transactions/** | ✅ (own only) | ✅ |
| GET /transactions/** | ✅ (own only) | ✅ |
| GET /admin/users | ❌ | ✅ |
| PATCH /admin/accounts/{id}/block | ❌ | ✅ |

### Ownership enforcement
- **Never** rely on path variables alone for authorization.
- In every service method that accesses account data: verify `account.getUserId().equals(currentUserId)`.
- Use a `SecurityUtils` helper to extract `userId` from `SecurityContextHolder`.

---

## 💸 TRANSACTION LOGIC (Critical)

### Transfer invariants
1. Source and target accounts must exist and be `ACTIVE`.
2. Source account must have `balance >= amount`.
3. Amount must be `> 0`.
4. To prevent deadlock on concurrent transfers: **always lock accounts by ID in ascending UUID order**.
5. Entire transfer executes in a single `@Transactional(isolation = REPEATABLE_READ)`.

### Pessimistic locking pattern
```java
// In AccountRepository:
@Lock(LockModeType.PESSIMISTIC_WRITE)
@Query("SELECT a FROM Account a WHERE a.id = :id")
Optional<Account> findByIdForUpdate(@Param("id") UUID id);
```

### Transfer pseudo-code
```
BEGIN TRANSACTION (REPEATABLE_READ)
  lock accounts in ascending id order
  validate: source.status == ACTIVE
  validate: target.status == ACTIVE
  validate: source.balance >= amount
  source.balance -= amount
  target.balance += amount
  save Transaction(type=TRANSFER, status=COMPLETED)
COMMIT
ON EXCEPTION → ROLLBACK, save Transaction(status=FAILED), rethrow
```

---

## 🌐 API CONTRACT

### Base URL: `/api/v1`

#### Auth
```
POST   /auth/register
POST   /auth/login
```

#### Accounts
```
POST   /accounts                    # Create account
GET    /accounts                    # List own accounts
GET    /accounts/{id}               # Get account details
GET    /accounts/{id}/statement     # Transaction history for account
```

#### Transactions
```
POST   /transactions/deposit        # { accountId, amount }
POST   /transactions/withdraw       # { accountId, amount }
POST   /transactions/transfer       # { sourceAccountId, targetAccountId, amount, description }
GET    /transactions/{id}           # Get transaction by ID
GET    /transactions?accountId=&type=&from=&to=&page=&size=   # Filtered history
```

#### Admin
```
GET    /admin/users                 # List all users (paginated)
PATCH  /admin/accounts/{id}/block   # Block account
PATCH  /admin/accounts/{id}/unblock # Unblock account
```

### Response envelope (errors)
```json
{
  "timestamp": "2026-04-15T12:00:00Z",
  "status": 400,
  "error": "INSUFFICIENT_FUNDS",
  "message": "Account ACC-001 has insufficient balance for the requested amount",
  "path": "/api/v1/transactions/withdraw"
}
```

---

## ⚙️ TECH STACK

| Component | Technology | Version |
|---|---|---|
| Language | Java | 21 (LTS) |
| Framework | Spring Boot | 3.4.x |
| Database | PostgreSQL | 16 |
| Migrations | Flyway | latest |
| ORM | Spring Data JPA / Hibernate | — |
| Security | Spring Security + JJWT | 0.12.x |
| Validation | Jakarta Validation (Bean Validation 3) | — |
| Mapping | MapStruct | 1.6.x |
| Boilerplate | Lombok | — |
| Testing | JUnit 5 + Testcontainers + MockMvc | — |
| Docs | SpringDoc OpenAPI (Swagger UI) | 2.x |
| Containerization | Docker + Docker Compose | — |
| Build | Maven | 3.9.x |

### Virtual Threads (Java 21)
```yaml
# application.yml
spring:
  threads:
    virtual:
      enabled: true
```

---

## 🐳 DOCKER COMPOSE

```yaml
# docker-compose.yml
services:
  postgres:
    image: postgres:16-alpine
    environment:
      POSTGRES_DB: vaultflow
      POSTGRES_USER: vaultflow
      POSTGRES_PASSWORD: secret
    ports:
      - "5432:5432"
    volumes:
      - postgres_data:/var/lib/postgresql/data
    healthcheck:
      test: ["CMD-SHELL", "pg_isready -U vaultflow"]
      interval: 5s
      timeout: 5s
      retries: 5

  pgadmin:
    image: dpage/pgadmin4
    environment:
      PGADMIN_DEFAULT_EMAIL: admin@vaultflow.com
      PGADMIN_DEFAULT_PASSWORD: admin
    ports:
      - "5050:80"
    depends_on:
      postgres:
        condition: service_healthy

volumes:
  postgres_data:
```

---

## 🧪 TESTING STRATEGY

### Layers
| Layer | Tool | What to test |
|---|---|---|
| Service (unit) | JUnit 5 + Mockito | Business logic, exceptions, edge cases |
| Repository | `@DataJpaTest` + Testcontainers | Queries, constraints, locking |
| API (integration) | `@SpringBootTest` + MockMvc | Full request/response cycle, security |

### Testcontainers base class
```java
@SpringBootTest(webEnvironment = RANDOM_PORT)
@AutoConfigureMockMvc
@Testcontainers
public abstract class BaseIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
        .withDatabaseName("vaultflow_test")
        .withUsername("test")
        .withPassword("test");

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }
}
```

### Minimum coverage requirements
- `TransactionService` — 100% branch coverage (it's the heart, no excuses)
- `AccountService` — 90%+
- All controllers — at least happy path + auth failure + validation failure

---

## 📁 KEY FILES CHECKLIST

```
├── docker-compose.yml
├── pom.xml
├── src/main/resources/
│   ├── application.yml
│   ├── application-dev.yml
│   └── db/migration/
│       ├── V1__create_users_table.sql
│       ├── V2__create_accounts_table.sql
│       ├── V3__create_transactions_table.sql
│       └── V4__add_indexes.sql
├── src/main/java/com/vaultflow/
│   ├── VaultFlowApplication.java
│   ├── config/
│   │   ├── SecurityConfig.java
│   │   ├── OpenApiConfig.java
│   │   └── JpaConfig.java
│   └── exception/
│       ├── GlobalExceptionHandler.java
│       ├── InsufficientFundsException.java
│       ├── AccountNotFoundException.java
│       ├── AccountBlockedException.java
│       └── UnauthorizedAccessException.java
└── src/test/java/com/vaultflow/
    ├── BaseIntegrationTest.java
    ├── transaction/TransactionServiceTest.java
    ├── account/AccountServiceTest.java
    └── auth/AuthControllerTest.java
```

---

## 🚀 DEVELOPMENT ROADMAP

### Phase 1 — Skeleton (Day 1)
- [ ] Spring Initializr: Web, Security, JPA, Validation, Flyway, PostgreSQL, Lombok, MapStruct
- [ ] `docker-compose.yml` running
- [ ] Flyway migrations V1–V4 applied
- [ ] `GET /health` returns 200

### Phase 2 — Auth (Day 2)
- [ ] `User` entity + Flyway
- [ ] `POST /auth/register` + `POST /auth/login`
- [ ] JWT filter wired into Security chain
- [ ] BCrypt password hashing

### Phase 3 — Accounts (Day 3)
- [ ] `Account` entity
- [ ] IBAN-like account number generator
- [ ] CRUD endpoints for accounts (owner-scoped)
- [ ] Admin block/unblock

### Phase 4 — Transactions (Day 4–5)
- [ ] `Transaction` entity
- [ ] Deposit / Withdraw
- [ ] Transfer with pessimistic locking
- [ ] `InsufficientFundsException`, `AccountBlockedException`
- [ ] Filtered transaction history (paginated)

### Phase 5 — Quality (Day 6)
- [ ] Testcontainers integration tests
- [ ] `GlobalExceptionHandler` with structured error responses
- [ ] SLF4J logging on all service methods (entry + exit for transfers)
- [ ] Swagger UI fully annotated

### Phase 6 — Polish (Optional)
- [ ] Rate limiting via Bucket4j
- [ ] Exchange rate integration (e.g., `api.exchangerate.host`)
- [ ] Redis caching for exchange rates (`@Cacheable`)
- [ ] PDF statement export (iText or JasperReports)

---

## ⛔ NON-NEGOTIABLE RULES (Agent Enforcement)

1. **Every PR-equivalent change must not break existing tests.**
2. **No `TODO` comments left in committed code** — either implement or create a tracked issue.
3. **DTOs are immutable** — use Java Records or Lombok `@Value`.
4. **Pagination is mandatory** on any endpoint returning a list — use `Pageable`.
5. **`BigDecimal` for all money.** If you write `double` for a monetary field, rewrite it.
6. **No hardcoded secrets** — use `application.yml` + environment variables.
7. **Each custom exception maps to exactly one HTTP status** — enforced in `GlobalExceptionHandler`.
8. **Account ownership check is not optional** — it must be in every service method touching account data.
