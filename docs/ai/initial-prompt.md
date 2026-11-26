# Initial prompt

The prompt that drove this solution, saved verbatim for reproducibility. Two sections were left out: the local repository-setup step (machine-specific paths) and the private interview-preparation notes.

---

# Role and goal
You are a senior Java backend engineer with deep experience in core banking systems (time deposits, interest accrual, postings). Complete the "Time Deposit Refactoring Kata" in this repository (my fork of ikigai-digital/time-deposit-take-home-kata) to a standard that would pass a strict senior-level review at a bank. Work autonomously end to end. Stop and ask me only if something is truly blocking (e.g. Docker is not running).

Evaluation priorities, in order:
1. The existing interest calculation behaviour is preserved exactly. This is money.
2. SCALABILITY. This is the main evaluation criterion, in two senses:
   a) Extensibility: new plan types and interest rules can be added without modifying existing code.
   b) Runtime: the solution behaves well with millions of deposits.
3. Clean hexagonal architecture and SOLID, without over-engineering.
4. High-value tests: characterization tests, boundaries, Testcontainers integration tests.
5. Clear documentation of assumptions, trade-offs and the AI-assisted workflow.

# Scope and hard constraints (from README.md; never violate)
- Read README.md fully before anything else.
- Implement the solution in Java only, inside `java/`. Do not touch the c#, kotlin, python or typescript folders.
- Exactly TWO REST endpoints. No more.
- No breaking changes to `org.ikigaidigital.TimeDeposit`: keep its package, name, constructor, getters and setter. Do not add withdrawals to it.
- Keep `org.ikigaidigital.TimeDepositCalculator` in its package. Keep its no-arg constructor and the `updateBalance(List<TimeDeposit>)` signature. Its observable behaviour must stay bit-for-bit identical: same double results, mutated in place.
- Handling invalid input and exceptions is not required. Do not build it.
- Never create branches or PRs in ikigai-digital. Push only to `origin` (my fork), branch `main`.

# Banking domain rules (apply everywhere)
- Money handling:
  - Use BigDecimal at the persistence and API boundaries, with DECIMAL(19,2) columns.
  - Never use float or double in the DB schema or in JSON mapping.
  - The legacy domain uses Double and must stay that way. Convert at the adapter boundary with scale 2 and RoundingMode.HALF_UP, and explain why in a short comment.
- The legacy arithmetic (double maths, then `new BigDecimal(interest).setScale(2, HALF_UP)`) is the "booked" behaviour. Reproduce it exactly; do NOT "fix" it. In the README, describe the precision risk and a migration path (a BigDecimal domain behind versioned interest policies) as a follow-up, not as a change.
- Interest is monthly: annual rate / 12. Take the rules from the current code, which is more precise than the README text; note the discrepancies:
  - no interest while days <= 30, for every plan;
  - basic: 1%;
  - student: 3% only while days < 366 ("no interest after 1 year");
  - premium: 5% only when days > 45;
  - unknown plan type: no interest, balance unchanged.
- Updating all balances is a financial posting:
  - It must be atomic: all deposits are credited or none.
  - Concurrent runs must be serialized, with no lost updates and no interleaving. Two concurrent calls must produce exactly the same result as two sequential calls.
  - Use the simplest robust mechanism, e.g. one transaction plus a PostgreSQL transaction-scoped advisory lock, and justify it.
- Calling the update endpoint twice credits interest twice, because the requirement describes a run. State this as an explicit assumption. In the README, describe the production answer (an interest-run ledger keyed by accrual period, idempotency key). Do not implement it and do not add endpoints for it.
- Withdrawals are read-only here: the GET returns them, and they do not affect interest under the current rules. The design must let a future rule use them.

# Scalability requirements (main criterion)
Extensibility:
- Replace the if/else chain with one Strategy per plan, e.g. an `InterestPolicy` interface plus a registry keyed by plan type.
- Express the cross-cutting "no interest in the first 30 days" rule once. Do not duplicate it in every plan.
- Adding a new plan = one new class plus its registration, with zero edits to the calculator.
- `new TimeDepositCalculator()` must keep working with the default policies. Spring can wire the same set.
- Leave obvious room for future complexity (tiered rates, rules that use withdrawals, rate tables) without building it. No speculative abstractions.
Runtime:
- Update-all must never load the whole table into memory:
  - Process in configurable chunks (default 1,000) using keyset pagination on id.
  - Call `TimeDepositCalculator.updateBalance` per chunk.
  - Persist with JDBC batch updates.
  - Memory use stays bounded regardless of the row count.
- GET-all must avoid N+1: use a fixed number of queries per page, e.g. deposits, then withdrawals `WHERE time_deposit_id IN (...)`. Keep the response a JSON array, as the README schema says. Mention streaming or pagination as a future evolution in the README.
- Add an index on `withdrawals.time_deposit_id`.

# Architecture (hexagonal) and stack
Packages under `org.ikigaidigital`:
- `domain`:
  - `TimeDeposit` and `TimeDepositCalculator` stay in their original package. Do not move them; moving them would be a breaking change.
  - Interest policies go next to them.
  - No Spring or JPA in the domain.
- `application`:
  - Inbound ports: `UpdateAllBalancesUseCase`, `GetAllTimeDepositsUseCase`.
  - Outbound ports: e.g. `TimeDepositRepository`.
  - Services implementing the use cases.
  - A read model for the GET (deposit plus its withdrawals).
- `adapter.in.web`:
  - Contract-first OpenAPI: `src/main/resources/openapi/time-deposits.yaml` plus `openapi-generator-maven-plugin` with interfaceOnly.
  - The controller implements the generated interface.
  - Swagger UI via springdoc, showing that contract.
- `adapter.out.persistence`:
  - Prefer Spring JDBC (JdbcClient or NamedParameterJdbcTemplate) for explicit batch control, and justify the choice over JPA.
  - Flyway migrations for the README tables (`timeDeposits`, `withdrawals`) with the required columns, types and FK. Decide between exact names and snake_case mapping, and note it.
  - Sample data loads only in a `local` profile, never in the base migrations.
- Dependencies point inward. Enforce this with an ArchUnit test.

Stack:
- Java 17 (the README says >= 17; keep reviewer compatibility).
- The latest stable Spring Boot 3.x, Maven with the wrapper (`mvnw`), PostgreSQL, Flyway, Testcontainers, JUnit 5, AssertJ, JaCoCo.
- No Lombok, no MapStruct.

Endpoints, exactly two:
- `GET /time-deposits` returns 200 with an array of `{id, planType, balance, days, withdrawals:[{id, amount, date}]}`.
- A POST command that updates all balances, e.g. `POST /time-deposits/balance-updates` returning 204. Justify POST: the command is not idempotent.

# Workflow (in this order; small atomic commits, each one compiling with tests green)
0. AI harness first (own commit):
   - `CLAUDE.md` with the project rules distilled from this prompt.
   - `.claude/settings.json` allowing mvnw, git and docker commands.
   - `.claude/agents/code-reviewer.md`: a review subagent focused on banking correctness, hexagonal boundaries, test quality and dead code.
   - This prompt saved as `docs/ai/initial-prompt.md` (omit the "Step 0 — repository setup" and "Interview preparation" sections).
1. Analysis. Write `docs/ANALYSIS.md` covering:
   - what exists and what is missing;
   - README vs code discrepancies (e.g. "1 year" = days < 366; annual rate / 12; the existing test asserts nothing);
   - your assumptions.
2. Safety net BEFORE refactoring, committed while the legacy code is still in place:
   a) Explicit boundary tests:
      - days 30/31, 45/46 and 365/366 for each plan;
      - unknown plan;
      - zero balance;
      - HALF_UP rounding cases;
      - several deposits in one list, mutated in place.
      Use descriptive test names. Replace the meaningless existing test.
   b) A golden-master test:
      - Keep a verbatim copy of the original algorithm in test sources as `LegacyTimeDepositCalculator`, clearly labelled as the test oracle.
      - Compare it with the production calculator across a deterministic grid: all plans plus an unknown one, days 0..800, varied balances.
      - Assert exact double equality.
3. Refactor the calculator to the policies in small steps, with tests green after each step.
4. Build the application, persistence and web layers. Tests:
   - Testcontainers PostgreSQL tests for the persistence adapter: a row count that is not a multiple of the chunk size, batch writes, withdrawals loading.
   - End-to-end API tests against the contract: GET shape, update-then-get values, money scale.
   - A concurrency test: two simultaneous update calls equal two sequential calls.
   - An ArchUnit test.
   - Prefer real objects over mocks; mock only at ports where really needed. Test behaviour and outcomes, not method calls.
5. Coverage review with JaCoCo. Use coverage as a guide; remove redundant tests.
6. Review:
   - Architecture and dependency review, then remove dead code (unused code, TODOs, commented-out code).
   - Run the `code-reviewer` subagent over the full diff and fix its findings.
7. `./mvnw clean verify` from a clean state must be green.
8. Documentation:
   - Keep the original task text in the root README.md. Add a short "Solution" section at the top that links to the docs.
   - `java/README.md`:
     - prerequisites;
     - how to run: a `compose.yaml` for Postgres, then `./mvnw spring-boot:run` with the `local` profile;
     - the Swagger UI URL, with step-by-step instructions to trigger both endpoints from Swagger, plus curl examples;
     - a Mermaid architecture diagram;
     - design decisions, an Assumptions list, a Scalability section, known limitations and next steps.
   - `docs/AI_ASSISTED_DEVELOPMENT.md`:
     - tools and model (Claude Code);
     - setup, rules files, the subagent and the prompt;
     - which parts were AI-assisted and why;
     - how the output was verified.
9. Push to `origin main`. Then print a final summary that re-checks every README requirement line by line and says where each one is implemented, plus the public URL of my fork.

# General rules
- Conventional Commits messages. One logical change per commit.
- Comments only where they justify an assumption or a decision.
- Do not add endpoints, features or abstractions that were not asked for.
- Every assumption goes into a code comment where relevant AND into the README Assumptions list.
