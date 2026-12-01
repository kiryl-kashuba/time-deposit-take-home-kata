# CLAUDE.md — project rules for AI agents

This repository is a fork of the ikigai-digital "Time Deposit Refactoring Kata".
The solution lives in `java/` only. The originating prompts are in `docs/ai/`
(`initial-prompt.md` for the build, `verification-prompt.md` for the verification pass);
this file is the distilled, always-loaded rule set.

## Hard constraints (never violate)
- Work only in `java/`. Never touch `csharp/`, `kotlin/`, `python/`, `typescript/`.
- Exactly TWO REST endpoints: `GET /time-deposits` and `POST /time-deposits/balance-updates`
  (springdoc documentation routes and Spring Boot's `/error` are not business endpoints;
  `TimeDepositApiIT` lists every registered handler).
- `org.ikigaidigital.TimeDeposit`: keep package, name, constructor, getters and setter. No withdrawals on it.
- `org.ikigaidigital.TimeDepositCalculator`: keep package, no-arg constructor and
  `updateBalance(List<TimeDeposit>)`. Observable behaviour must stay bit-for-bit identical
  (same `double` results, list elements mutated in place). The golden-master test is the oracle.
- No invalid-input or exception handling (explicitly out of scope).
- Push only to `origin` (the fork), branch `main`. Never create branches or PRs in ikigai-digital.

## Banking rules
- Money is `BigDecimal` at persistence and API boundaries; DB columns are `DECIMAL(19,2)`.
  Never `float`/`double` in the schema or JSON mapping.
- The legacy domain uses `Double` and stays that way. Convert at the adapter boundary
  with scale 2 and `RoundingMode.HALF_UP`; the reason is documented in `docs/DESIGN.md` (Money).
- Legacy arithmetic (`double` maths, then `new BigDecimal(interest).setScale(2, HALF_UP)`)
  is the booked behaviour. Do not "fix" it; document the migration path instead.
- Interest rules (from code, which wins over README text): no interest while `days <= 30`;
  basic 1%; student 3% only while `days < 366`; premium 5% only when `days > 45`;
  unknown plan type (case-sensitive) earns nothing. Monthly = annual rate / 12.
- Update-all is a posting: one transaction plus `pg_advisory_xact_lock`, chunks read with
  `FOR NO KEY UPDATE` (never `FOR UPDATE`: it blocks withdrawal inserts through the FK check),
  so it is atomic and concurrent runs serialize. Calling it twice credits twice
  (documented assumption).
- |balance| < 1e13 (CHECK in migration `V1`): below 2^44 the double domain posts exact cents; never raise it.

## Scalability rules
- One `InterestPolicy` per plan, registered in `DefaultInterestPolicies`.
  New plan = one new class + one registration line, zero calculator edits.
- The 30-day minimum term is expressed once (`MinimumTermInterestPolicy`).
- Update-all processes keyset-paginated chunks (`time-deposits.chunk-size`, default 1000),
  calls `updateBalance` per chunk and writes with JDBC batch updates. Never load the whole table.
- GET-all uses a fixed number of queries per page (deposits, then withdrawals `IN (...)`). No N+1.
  The JSON array is streamed page by page (`TimeDepositJsonArray`); never collect the portfolio in memory.

## Architecture
- Domain: `org.ikigaidigital` (exact package). Plain Java only: no Spring, no JDBC, no Jackson.
- Application: `org.ikigaidigital.application` — ports (`port.in`, `port.out`), services, read model.
  May use only the domain, the JDK and `@Transactional`.
- Adapters: `adapter.in.web` (contract-first OpenAPI, generated interface) and
  `adapter.out.persistence` (Spring JDBC + Flyway). Adapters never depend on each other.
- Wiring: `org.ikigaidigital.bootstrap`. ArchUnit (`ArchitectureTest`) enforces all of this.
- Java 17, Spring Boot 3.5.x, Maven wrapper. No Lombok, no MapStruct.

## Workflow
- Build and test: `cd java && ./mvnw clean verify` (needs Docker for Testcontainers).
- Small atomic Conventional Commits; every commit compiles with tests green.
- Comments only where a non-obvious decision would otherwise be lost.
- Code comments are kept to a handful of essential lines (the author's choice); every assumption is in the
  Assumptions list of `docs/DESIGN.md` and summarised in `java/README.md`.
- Do not add endpoints, features or abstractions that were not asked for.
- Before finishing a change, run the `code-reviewer` subagent over the diff.
