# VaultFlow - Personal Finance Management API

This is a Spring Boot application implementing a robust personal finance management system with JWT-based authentication and pessimistic locking for transactions.

## Features

- **Authentication & Security**:
  - User registration and login with JWT tokens (HS256).
  - Role-based access control (`USER`, `ADMIN`).
  - Secure password hashing with BCrypt.
- **Account Management**:
  - Automated IBAN-like account number generation.
  - Multi-currency support (`USD`, `EUR`, `RUB`, `GBP`).
  - Account status management (`ACTIVE`, `BLOCKED`).
- **Transaction Engine**:
  - **Deposit**: Top up account balance.
  - **Withdraw**: Securely withdraw funds.
  - **Transfer**: Transfer funds between accounts with pessimistic locking to prevent race conditions.
  - Transaction history with pagination and filtering.
- **Infrastructure**:
  - Pessimistic locking for concurrent transaction safety.
  - Database migrations with Flyway.
  - Global exception handling with structured error responses.
  - Swagger UI / OpenAPI 3.0 documentation.
  - Dockerized PostgreSQL & pgAdmin environment.

## Prerequisites

- **Java 25** (LTS)
- **Maven 3.8+**
- **Docker & Docker Compose**

## Getting Started

### 1. Set up the environment
```bash
docker-compose up -d
```

### 2. Run the application
```bash
mvn spring-boot:run
```
The API will be available at `http://localhost:8080/api/v1`.

## API Endpoints

### Authentication
- `POST /api/v1/auth/register` - Create new user.
- `POST /api/v1/auth/login` - Authenticate and get JWT.

### Accounts
- `POST /api/v1/accounts` - Create a new account (authenticated).
- `GET /api/v1/accounts` - List own accounts.
- `GET /api/v1/accounts/{id}` - Get account details.

### Transactions
- `POST /api/v1/transactions/deposit` - Deposit funds.
- `POST /api/v1/transactions/withdraw` - Withdraw funds.
- `POST /api/v1/transactions/transfer` - Transfer between accounts.
- `GET /api/v1/transactions` - Filtered transaction history (paginated).

### Admin
- `PATCH /api/v1/admin/accounts/{id}/block` - Block account.
- `PATCH /api/v1/admin/accounts/{id}/unblock` - Unblock account.

## Manual Testing Guide

1. **Register & Login**:
   ```bash
   # Register
   curl -X POST http://localhost:8080/api/v1/auth/register -H "Content-Type: application/json" -d '{"email":"dev@vaultflow.com","password":"secret","fullName":"Senior Dev"}'
   
   # Login (Copy accessToken)
   curl -X POST http://localhost:8080/api/v1/auth/login -H "Content-Type: application/json" -d '{"email":"dev@vaultflow.com","password":"secret"}'
   ```

2. **Manage Accounts**:
   ```bash
   # Create Account
   curl -X POST http://localhost:8080/api/v1/accounts -H "Authorization: Bearer <TOKEN>" -H "Content-Type: application/json" -d '{"currency":"USD"}'
   ```

3. **Execute Transaction**:
   ```bash
   # Deposit 1000
   curl -X POST http://localhost:8080/api/v1/transactions/deposit -H "Authorization: Bearer <TOKEN>" -H "Content-Type: application/json" -d '{"accountId":"<UUID>","amount":1000}'
   ```

## Project Structure

```
src/main/java/com/vaultflow/
├── account/         # Account logic & IBAN generation
├── auth/            # JWT & Security filters
├── common/          # Shared DTOs & Tools
├── config/          # Spring & Security configuration
├── exception/       # Global error handling
├── transaction/     # Core Transaction Engine (Pessimistic Locking)
└── user/            # User entities & repositories
```

## Technical Details

- **Concurrency**: Transactions use `PESSIMISTIC_WRITE` locks ordered by Account UUID to prevent deadlocks in transfers.
- **Java 25**: Optimized for modern JVM features (Virtual Threads enabled in properties).
- **Validation**: Strict BigDecimal usage for all monetary values.

## Documentation

Access Swagger UI at: `http://localhost:8080/swagger-ui/index.html`
