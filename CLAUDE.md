# Paper Markets

Paper-trading platform on real Polymarket and Kalshi data. Simulated credits only.

## Hard rules
- No real money, crypto, wallets or payments. Never send orders to Kalshi or Polymarket: adapters only read.
- Money and prices are `BigDecimal` in Java and `NUMERIC` in Postgres. Never `double` for either.
- All credit changes go through `LedgerService`, inside a transaction, with the account row locked.
- Lock order: market row, then account rows by ascending id, then positions. Never the reverse.
- Never hold a database transaction open across a network call.
- Every query for user-owned data filters by the session user's id. Ids from the client are never trusted for ownership.
- Never delete or weaken a test to make it pass.
- Secrets live in environment variables only.
- Ask before changing the stack or adding a paid service.

## Layout
- `backend/` Java 25, Spring Boot 4.2, Maven Wrapper. One package per module under `com.papermarkets`.
  Each module is layered: controller, service, repository, DTOs.
- `frontend/` React 19 with JavaScript (no TypeScript), Vite, Tailwind, TanStack Query.
- Flyway migrations in `backend/src/main/resources/db/migration`. Never edit one that has been pushed.

## Commands
- Database: `docker compose up -d db`
- Backend: `cd backend && ./mvnw spring-boot:run` (reads `DATABASE_*` variables)
- Backend checks: `./mvnw verify` (Spotless, unit tests `*Test`, integration tests `*IT` on Testcontainers)
- Format: `./mvnw spotless:apply`
- Frontend: `cd frontend && npm run dev`, checks `npm run lint && npm test && npm run build`
- End to end: `npm run e2e` with the backend and database running

## Workflow per task
Acceptance criteria in CHECKLIST.md, implement with tests, run all checks, verify in the running app,
check for secrets, Conventional Commit, push.
