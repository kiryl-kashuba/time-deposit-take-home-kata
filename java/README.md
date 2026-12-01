# Time Deposits — Java solution

Spring Boot 3.5 / Java 17: two endpoints, PostgreSQL + Flyway, contract-first OpenAPI, hexagonal architecture. The legacy calculator is split into one `InterestPolicy` per plan with bit-for-bit identical results (golden-master test).

## Run it
1. `docker compose up -d`
2. `./mvnw spring-boot:run -Dspring-boot.run.profiles=local` (Windows PowerShell: `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local"`)
3. Open http://localhost:8080/swagger-ui/index.html: `GET /time-deposits` → Try it out → Execute (200); `POST /time-deposits/balance-updates` → Execute (204); GET again shows the credited balances.
4. Tests: `./mvnw clean verify` (Docker required; Windows: `.\mvnw.cmd clean verify` in PowerShell, `mvnw.cmd clean verify` in cmd).

## Assumptions
- Rules follow the code: interest from day 31, student until day 365, premium from day 46, unknown plans earn nothing, monthly = annual rate / 12.
- The legacy double arithmetic and rounding are the booked behaviour and are kept exactly; |balance| < 1e13 keeps every posting exact to the cent.
- Each POST is one interest run (twice = credited twice); `days` is input data; withdrawals are returned but do not affect interest.
- Database names are snake_case (`time_deposits.plan_type`, `withdrawals.time_deposit_id`); invalid input is out of scope.

## Design and scalability
- New plan = one `InterestPolicy` class + one line in `DefaultInterestPolicies`; the 30-day rule is one decorator.
- POST: one transaction, advisory lock, keyset chunks of 1,000, JDBC batch updates (1M deposits in 26–32 s, ~53 MB heap); GET streams the array, 2 queries per page.
- Details (all shells, tests, decisions, full assumptions, limitations): [`docs/DESIGN.md`](../docs/DESIGN.md); also [`docs/ANALYSIS.md`](../docs/ANALYSIS.md), [`docs/AI_ASSISTED_DEVELOPMENT.md`](../docs/AI_ASSISTED_DEVELOPMENT.md).
