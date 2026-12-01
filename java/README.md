# Time Deposits — Java solution

Spring Boot 3.5 service (Java 17) for the XA Bank time deposit kata: two REST endpoints,
PostgreSQL with Flyway, a contract-first OpenAPI API, and the legacy interest calculator
refactored into pluggable policies **without changing a single booked cent**.

**At a glance (the five-minute version)**

- **Run:** `docker compose up -d`, then `./mvnw spring-boot:run -Dspring-boot.run.profiles=local`, then
  open http://localhost:8080/swagger-ui/index.html. Windows variants are in [Run it](#run-it).
- **Behaviour unchanged:** `TimeDeposit` and the `updateBalance` signature are untouched; a golden
  master compares the refactored calculator bit for bit with a verbatim copy of the original.
- **Extensible:** one `InterestPolicy` per plan, registered in `DefaultInterestPolicies`; the 30-day rule
  is a decorator written once. A new plan is one class plus one line.
- **Scales:** keyset chunks and JDBC batches for the posting, two queries per page and a streamed array
  for GET; measured flat memory with 1,000,000 deposits ([Scalability](#scalability)).
- **Safe posting:** one transaction (all or nothing), runs serialized, withdrawals not blocked; calling
  it twice credits twice by design ([Assumptions](#assumptions)).
- **Trade-offs and next steps:** [Known limitations and next steps](#known-limitations-and-next-steps).

- [Prerequisites](#prerequisites)
- [Run it](#run-it)
- [Trigger the endpoints from Swagger UI](#trigger-the-endpoints-from-swagger-ui)
- [Tests](#tests)
- [Architecture](#architecture)
- [Design decisions](#design-decisions)
- [Assumptions](#assumptions)
- [Scalability](#scalability)
- [Known limitations and next steps](#known-limitations-and-next-steps)

## Prerequisites

- JDK 17 or newer (`java -version`). Maven is not needed: the Maven wrapper is included.
- Docker with Compose v2, running. It provides PostgreSQL for local runs and for the Testcontainers tests.
- Free port 5432 (PostgreSQL) and 8080 (the service).

## Run it

All commands run from this `java/` directory.

1. Start PostgreSQL:

   ```bash
   docker compose up -d
   ```

2. Start the service with the `local` profile, which also loads seven sample deposits and three withdrawals:

   ```bash
   ./mvnw spring-boot:run -Dspring-boot.run.profiles=local
   ```

   On Windows PowerShell (the quotes stop PowerShell from splitting the `-D` argument at the dots):

   ```powershell
   .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local"
   ```

   On Windows cmd:

   ```bat
   mvnw.cmd spring-boot:run -Dspring-boot.run.profiles=local
   ```

3. Stop it with `Ctrl+C`, then remove the database:

   ```bash
   docker compose down -v
   ```

Without the `local` profile the schema is created empty. Connection settings can be overridden
with `DB_URL`, `DB_USERNAME` and `DB_PASSWORD`. The chunk size is `time-deposits.chunk-size`
(default 1000, allowed 1..10,000).

## Trigger the endpoints from Swagger UI

Swagger UI: **http://localhost:8080/swagger-ui/index.html**

It displays the hand-written contract `src/main/resources/openapi/time-deposits.yaml`
(also served raw at http://localhost:8080/openapi/time-deposits.yaml).

1. Open the Swagger UI URL above. The **time-deposits** section lists exactly two operations.
2. Read the current state: expand **GET /time-deposits**, click **Try it out**, then **Execute**.
   The response is `200` with every deposit and its withdrawals. With the sample data,
   deposit 1 (`basic`, 45 days) has balance `1234567.00`.
3. Run the monthly interest posting: expand **POST /time-deposits/balance-updates**,
   click **Try it out**, then **Execute**. The response is `204 No Content`.
4. Execute **GET /time-deposits** again. Deposit 1 is now `1235595.81` (1% a year / 12, rounded to cents),
   deposit 3 (`student`, 200 days) `5012.50`, deposit 6 (`premium`, 90 days) `20083.33`.
   Deposit 2 (30 days), 4 (student after a year), 5 (premium at 45 days) and 7 (unknown plan) are unchanged.
5. Executing the POST again credits another month (see [Assumptions](#assumptions)).

Note: Swagger UI pretty-prints the response with JavaScript numbers, so it displays `1234567.00` as
`1234567` and `250.50` as `250.5`. The response itself always carries two fraction digits; curl shows
the raw body.

The same with curl (bash, macOS, Linux, Git Bash, and Windows cmd, where `curl` is the built-in `curl.exe`):

```bash
curl -s http://localhost:8080/time-deposits
```

```bash
curl -i -X POST http://localhost:8080/time-deposits/balance-updates
```

In Windows PowerShell 5.1, `curl` is an alias of `Invoke-WebRequest` and rejects these flags. Call
`curl.exe` explicitly:

```powershell
curl.exe -s http://localhost:8080/time-deposits
```

```powershell
curl.exe -i -X POST http://localhost:8080/time-deposits/balance-updates
```

or use the PowerShell cmdlets (`Invoke-RestMethod` parses the JSON into numbers and drops trailing zeros
when it prints them; `-UseBasicParsing` keeps Windows PowerShell 5.1 from needing Internet Explorer's
engine and is harmless in PowerShell 7):

```powershell
Invoke-RestMethod http://localhost:8080/time-deposits
```

```powershell
Invoke-WebRequest -UseBasicParsing -Method Post http://localhost:8080/time-deposits/balance-updates
```

Response shape of `GET /time-deposits`:

```json
[
  {
    "id": 1,
    "planType": "basic",
    "balance": 1234567.00,
    "days": 45,
    "withdrawals": [
      { "id": 1, "amount": 500.00, "date": "2024-03-15" }
    ]
  }
]
```

## Tests

```bash
./mvnw clean verify
```

On Windows: `mvnw.cmd clean verify` (cmd) or `.\mvnw.cmd clean verify` (PowerShell).

Runs unit tests (Surefire), integration tests against PostgreSQL in Testcontainers (Failsafe, `*IT`),
ArchUnit, and JaCoCo with a 95% line and branch floor (currently ~98% lines, 100% branches;
report at `target/site/jacoco/index.html`). Docker must be running.

| Test | What it proves |
|---|---|
| `TimeDepositCalculatorTest` | Characterization of the booked behaviour: days 29/30/31, 44/45/46, 364/365/366 for each plan, unknown and case-mismatched plans, zero balance, HALF_UP on the exact binary value (18.00 basic books 0.01, not 0.02), non-cent double sums, in-place mutation. Written before the refactoring. |
| `TimeDepositCalculatorGoldenMasterTest` | Production calculator vs `LegacyTimeDepositCalculator` (verbatim copy of the original, test-only oracle): all plans plus unknown ones, days 0..800, fixed and seeded balances, three consecutive runs, and every cent from 0.00 to 2,000.00. Exact bit equality. |
| `InterestPolicyExtensionTest` | A new plan is one class plus one registration; duplicate plan types are rejected. |
| `UpdateAllBalancesServiceTest`, `GetAllTimeDepositsServiceTest` | Chunking and paging logic with in-memory fakes of the ports; GET hands over each page before it reads the next. |
| `TimeDepositJsonArrayTest` | The streamed GET body is the contract's JSON array; a client that disconnects ends the stream with the original `IOException`; a read failure is rethrown unchanged. |
| `PersistenceAdapterIT` | Real schema: keyset chunks over 2,503 rows (1000/1000/503), one batch statement per chunk, cent rounding on write, two queries per GET page (no N+1), the advisory lock blocks a second transaction until the first ends. |
| `TimeDepositApiIT` | Whole app over HTTP: responses validated against the OpenAPI contract, exact JSON shape, the streamed array valid and every withdrawal on its own deposit across page boundaries (0, 1, 100, 101, 250 deposits at page size 100), two fraction digits on the wire, update-then-get values, money exact to the cent through posting, database and JSON (0.10, 1.37, 1234567.89, 9999999999999.99, ...), the schema rejects a balance outside the exact range, and a posting that would leave it in a later chunk is rolled back as a whole, two POSTs credit twice, the complete list of registered handlers (exactly two endpoints), Swagger UI shows the contract. |
| `BalanceUpdateConcurrencyIT` | 2 and 5 simultaneous POSTs give exactly the same balances as the same number of sequential POSTs. |
| `BalanceUpdateAtomicityIT` | A failure in the third chunk leaves every balance unchanged. |
| `WithdrawalDuringPostingIT` | While a posting run is paused after its first chunk, a withdrawal for an already locked deposit is recorded within a 2 s `lock_timeout` (it timed out with `FOR UPDATE`). |
| `ConsistentSnapshotIT` | A posting committed between two GET pages is not visible in that GET. |
| `ArchitectureTest` | Dependencies point inward (see below). |

Every safety test was checked to fail when the guarantee it protects is removed: rounding
"fixed" to `BigDecimal.valueOf`, advisory lock and row locks both removed (either one alone still
serializes runs, see Design decisions), `@Transactional` removed,
`REPEATABLE READ` removed, the balance `CHECK` removed, a Spring annotation added to the domain. PIT
mutation testing on the domain (run once, not part of the build) killed 26 of 26 mutants.

## Architecture

```mermaid
flowchart LR
    client([HTTP client / Swagger UI])

    subgraph web["adapter.in.web"]
        api["TimeDepositsApi<br/>(generated from time-deposits.yaml)"]
        ctrl[TimeDepositController]
        stream["TimeDepositJsonArray<br/>(streams the GET body)"]
    end

    subgraph app["application"]
        inports["port.in<br/>UpdateAllBalancesUseCase<br/>GetAllTimeDepositsUseCase"]
        services["service<br/>UpdateAllBalancesService<br/>GetAllTimeDepositsService"]
        outports["port.out<br/>TimeDepositRepository<br/>TimeDepositReadRepository"]
        readmodel["readmodel<br/>TimeDepositView, WithdrawalView"]
    end

    subgraph domain["domain: org.ikigaidigital"]
        calc[TimeDepositCalculator]
        registry[InterestPolicyRegistry]
        policies["Basic / Student / Premium<br/>InterestPolicy"]
        minterm[MinimumTermInterestPolicy]
        td[TimeDeposit]
    end

    subgraph persistence["adapter.out.persistence"]
        jdbc["JdbcTimeDepositRepository<br/>JdbcTimeDepositReadRepository"]
    end

    db[(PostgreSQL<br/>time_deposits, withdrawals)]
    boot["bootstrap<br/>TimeDepositApplication<br/>ApplicationConfiguration"]

    client --> ctrl
    ctrl -. implements .-> api
    ctrl --> inports
    ctrl --> stream --> inports
    services -. implements .-> inports
    services --> outports
    services --> calc
    calc --> registry --> minterm --> policies
    jdbc -. implements .-> outports
    jdbc --> db
    boot -. wires .-> services
```

Enforced by `ArchitectureTest`:

- **Domain** = the exact package `org.ikigaidigital` (`TimeDeposit` and `TimeDepositCalculator`
  cannot move without a breaking change, so the policies live next to them). JDK only.
- **Application** depends only on the domain, the JDK and `@Transactional`.
  The use case owns the unit of work, so transaction demarcation is an application concern.
- **Adapters** never depend on each other or on services, only on ports.
- **Bootstrap** wires everything; nothing depends on it.

## Design decisions

**Interest policies (Strategy + registry).** Each plan is an `InterestPolicy` that returns the
unrounded monthly interest in the legacy `double` arithmetic. `InterestPolicyRegistry` maps plan
type to policy; unknown types earn nothing. `DefaultInterestPolicies` is the single place where
plans are registered. The 30-day minimum term is one decorator, `MinimumTermInterestPolicy`,
applied to the existing plans at registration, because the README limits it to "existing plans".
`new TimeDepositCalculator()` uses the defaults; a second constructor takes any registry, and Spring
wires the same default set. Rounding and crediting stay in the calculator, exactly as before.

Adding a plan, e.g. "vip: 7% only after 60 days":

```java
public final class VipInterestPolicy implements InterestPolicy {
    public String planType() { return "vip"; }
    public double monthlyInterest(TimeDeposit deposit) {
        return deposit.getDays() > 60 ? InterestPolicy.monthlyShareOfAnnualRate(deposit.getBalance(), 0.07) : 0;
    }
}
```

plus `new VipInterestPolicy()` in `DefaultInterestPolicies`. The calculator does not change.

**Booked arithmetic kept bit-for-bit.** `new BigDecimal(double)` rounds the exact binary value,
so e.g. a basic deposit of 18.00 books 0.01 although the decimal interest is 0.015. This is what
the bank has been booking; changing it is a business decision, not a refactoring.

**Money.** `DECIMAL(19,2)` columns and `BigDecimal` in the API (`type: number` in OpenAPI,
generated as `BigDecimal`, serialized with plain digits). The domain stays `Double`; the persistence
adapter converts at the boundary (`Money`): `BigDecimal.valueOf(double).setScale(2, HALF_UP)`,
because the double sum is not always a whole cent (6.02 + 0.01 = 6.029999999999999).

**Posting = one transaction + one advisory lock.** `UpdateAllBalancesService` runs in one
transaction (atomic: all deposits or none) and first takes `pg_advisory_xact_lock`. A second run
waits, then reads the committed results of the first, so concurrent runs equal sequential runs.
Alternatives considered: `SERIALIZABLE` (correct, but forces retry logic for a long transaction),
`LOCK TABLE` (also blocks unrelated writers), row locks only. Chunk reads do use `FOR NO KEY UPDATE` (those
rows are updated in the same transaction anyway, and it prevents overwriting any other writer of a
balance), and verification showed that these row locks alone already serialize two runs today: both
walk the ids in the same order, so the second blocks on the first chunk until the first commits. That
is a side effect of traversal order, though. The advisory lock states the rule explicitly, keeps
working if chunks are ever processed in another order or in parallel, and stops the second run before
it reads anything; PostgreSQL releases it on commit or rollback. Lock order is always advisory lock,
then rows by ascending id, so runs cannot deadlock. The concurrency test fails only when both are
removed. The row lock mode matters for normal banking traffic: `FOR UPDATE` would also conflict with the
`FOR KEY SHARE` lock that inserting a withdrawal takes on its deposit (foreign-key check), so every new
withdrawal for an already processed deposit would wait for the whole run. `FOR NO KEY UPDATE` protects
the balance just as well and lets withdrawals through (`WithdrawalDuringPostingIT`).

**Consistent, streamed reads.** `GET` runs in a read-only `REPEATABLE READ` transaction, so all its
pages see one snapshot: a posting is visible completely or not at all. The JSON array is written to the
response page by page while it is read (`TimeDepositJsonArray`, bound to the contract's `TimeDepositList`
schema through the generator's `schemaMappings`), so the contract and the response shape are unchanged
but only one page is in memory. Trade-off: the `200` status is sent before the last page is read, so a
database failure mid-stream truncates the body instead of returning `500`, and the read transaction stays
open while a slow client downloads.

**Spring JDBC instead of JPA.** The workload is keyset reads and batch updates over potentially
millions of rows. `NamedParameterJdbcTemplate` gives explicit SQL, explicit batching and no
persistence context (no dirty checking, no first-level cache growth).

**Contract first.** `time-deposits.yaml` is the source of truth; `openapi-generator-maven-plugin`
generates an interface-only API (`interfaceOnly`) and DTOs; `TimeDepositController` implements it.
Swagger UI is configured to show that file, not a document reverse-engineered from code. springdoc
also registers `/swagger-ui.html`, `/v3/api-docs`, `/v3/api-docs.yaml` and `/v3/api-docs/swagger-config`
(Swagger UI needs the last one for its configuration), and Spring Boot registers `/error`. These are
documentation and framework plumbing, not business endpoints; `TimeDepositApiIT` lists every registered
handler, so any additional endpoint fails the build. springdoc's scanning of the controllers is switched
off and `/v3/api-docs` serves the same hand-written contract (`OpenApiContractWebConfig`): a document
derived from the code could not describe the streamed GET body and would contradict the contract.

**POST for the update.** The command is not idempotent (each call is a new interest run), so `PUT`
would be wrong. It is modelled as creating a "balance update": `POST /time-deposits/balance-updates`,
`204 No Content`.

**Schema naming.** PostgreSQL snake_case: `timeDeposits` → `time_deposits`, `planType` →
`plan_type`, `timeDepositId` → `time_deposit_id`. Unquoted camelCase would be folded to lowercase
anyway, and quoted identifiers are error-prone. The JSON keeps the README's camelCase names.

**Sample data** is a repeatable Flyway migration in `db/sample`, added to the Flyway locations only
by the `local` profile. Base migrations never contain data.

## Assumptions

Each one also appears as a comment where it matters in the code.

1. **The code is the specification** where it is more precise than the README: rates are annual and
   credited monthly (annual rate / 12); interest starts on day 31 (`days > 30`); premium starts on
   day 46 (`days > 45`); student stops from day 366 (`days < 366`).
2. **A year is 365 days** for the student rule. No leap-year handling.
3. **The legacy double arithmetic and rounding are the booked behaviour** and are reproduced exactly.
4. **Each POST is a new interest run**: calling it twice credits interest twice (see next steps for
   idempotency).
5. **`days` is supplied data.** The posting does not age deposits, because the legacy calculator does
   not and the README does not ask for it.
6. **Withdrawals are informational**: returned by GET, not used by any current interest rule.
7. **Unknown plan types earn nothing and keep their balance.** Matching is case-sensitive
   (`"Basic"` is unknown), as in the legacy code.
8. **The 30-day minimum term applies to the three existing plans.** A future plan may opt out.
9. **The posting must be atomic and concurrent postings must be serialized**, because it is a
   financial posting.
10. **Money has two fraction digits** (`DECIMAL(19,2)`); stored balances are rounded HALF_UP to cents.
11. **|balance| stays below 10¹³ (10 trillion).** The legacy `double` arithmetic posts exact cents
    only below 2⁴⁴ ≈ 1.76 × 10¹³: there the double steps are at most 2⁻⁹, so the four rounding errors
    (balance, interest, sum, decimal conversion) stay under 0.004, below half a cent
    (`ExactPostingRangeTest` samples both sides of 2⁴⁴; separately measured: 0 of 3 million random
    postings off below 2⁴⁴, ~0.02% in [2⁴⁴, 2⁴⁵), 15% in [2⁴⁵, 2⁴⁶)). A `CHECK` in the schema rejects larger balances, so a posting
    that would cross the limit fails and rolls back as a whole instead of storing a wrong cent.
12. **GET returns one JSON array** of all deposits, as the README schema implies (no pagination).
    It is streamed page by page, so memory does not grow with the portfolio.
13. **Database names are snake_case** (mapping above).
14. **Invalid input is not handled** (out of scope). `NOT NULL` columns keep null plan types and
    balances out of the database.
15. **Documentation routes are not endpoints.** springdoc's Swagger UI and API-docs routes and Spring
    Boot's `/error` are documentation and framework plumbing; the two business endpoints are the only
    others, and `TimeDepositApiIT` fails if any handler is added.

## Scalability

**Extensibility**

- New plan: one class plus one registration line; calculator, services and adapters untouched.
- Cross-cutting rules are decorators (the minimum term is one); they compose with any plan.
- Policies receive the whole `TimeDeposit`, so tiered rates or rate tables need no contract change.
- A withdrawal-aware rule would extend the policy input from `TimeDeposit` to a small context
  (deposit plus its withdrawals); the read side already loads withdrawals in batches, and the legacy
  `updateBalance(List<TimeDeposit>)` would remain as an adapter over it. Not built: no rule needs it yet.

**Runtime**

- The posting never loads the table: keyset pagination on the primary key (`id > :lastId ORDER BY id
  LIMIT :chunk`), `updateBalance` per chunk, one JDBC batch `UPDATE` per chunk. Memory is bounded by
  the chunk size, not by the row count. Keyset pagination stays fast at any depth, unlike `OFFSET`.
- GET uses exactly two queries per page (deposits, then `withdrawals WHERE time_deposit_id IN (...)`),
  backed by `idx_withdrawals_time_deposit_id`. No N+1. The array is streamed, one page in memory.
- Measured against PostgreSQL 16 with 1,000,000 deposits and 2,000,000 withdrawals, `-Xmx256m`,
  chunk size 1000, 4 CPUs (counts from `pg_stat_statements`):

  | Call | Result | Time | Peak heap | Statements |
  |---|---|---|---|---|
  | `POST /time-deposits/balance-updates` | 204 | 26–32 s | 53 MB | 1 advisory lock, 1,001 keyset `SELECT ... FOR NO KEY UPDATE`, 1,000,000 `UPDATE`s sent in 1,000 JDBC batches; ~250 MB of WAL and 1,000,000 dead row versions per run |
  | `GET /time-deposits` (180 MB of JSON) | 200 | ~6 s, first byte after 75 ms | 61 MB | 1,001 deposit pages + 1,000 withdrawal queries |

  Before streaming, the same GET failed with `OutOfMemoryError` (HTTP 500) because the whole
  portfolio was materialised twice (read models, then DTOs).
- **Trade-off: one transaction for the whole posting.** It is what makes the run "all or nothing", and it
  is acceptable for a monthly batch of a few million deposits, but its costs grow linearly:
  - every processed deposit stays row-locked until the end (locks live in the row headers, so memory is
    not the issue). Withdrawals are not blocked (`FOR NO KEY UPDATE`), but any other balance writer
    waits for the whole run;
  - ~250 MB of WAL per million deposits, written during the run (streaming replicas receive it as it is
    written; logical-decoding consumers such as CDC tools receive the whole transaction only at commit);
  - the open transaction holds back vacuum for the whole database while it runs, and leaves a million
    dead row versions per million deposits to clean afterwards;
  - the POST is synchronous: ~30 s per million deposits, so at tens of millions it outlives typical HTTP
    and proxy timeouts, while the server keeps working and commits on its own;
  - a failure at 90% rolls back everything, and the next run starts from zero.
  The production design is a posting ledger keyed by (deposit, accrual period): each chunk commits its
  postings and balances together, a rerun skips what is already posted (idempotent and resumable), and
  the run becomes an asynchronous job with its own status resource. That needs a third endpoint, which
  the README rules out, so it is described here and not built.
- **A second POST waits.** `pg_advisory_xact_lock` makes a concurrent POST wait for the whole running
  posting (measured: ~60 s for a second POST started 9 s into a 1M-deposit run) and then credit another
  month, which is the documented "serialized, credits twice" behaviour. The alternative for an API that
  should refuse instead of queue is `pg_try_advisory_xact_lock` with `409 Conflict`.

## Known limitations and next steps

- **Precision (follow-up, not a change).** `double` arithmetic and rounding of the binary value are not
  what a bank would design today. Migration path: introduce a `BigDecimal` domain behind *versioned*
  interest policies (e.g. `v1` = legacy double behaviour, `v2` = decimal arithmetic with explicit
  rounding), choose the version per accrual period, run `v2` in shadow mode and reconcile the
  differences, then switch at a period boundary with business sign-off and record the policy version
  on every posting.
- **Idempotency (follow-up).** Production answer: an interest-run ledger keyed by accrual period, e.g.
  `interest_runs(accrual_period PRIMARY KEY, status, started_at, completed_at)` plus
  `interest_postings(run_id, time_deposit_id, amount, UNIQUE (run_id, time_deposit_id))`, and an
  `Idempotency-Key` on the command. A repeated request for the same period returns the original result
  instead of crediting again. This also gives an audit trail and makes partitioned, resumable runs
  possible (each chunk commits its postings; the run completes when all deposits are posted).
- **GET returns the whole portfolio in one response.** Memory is bounded, but response size and the
  duration of the read transaction grow with the portfolio, and a failure mid-stream truncates the body
  (logged at `ERROR`). The read transaction holds a pooled connection while the client downloads, so
  slow or stalled clients can exhaust the pool (HikariCP default: 10) and make the posting fail waiting
  for a connection, and the long-lived snapshot delays vacuum of the rows a posting rewrites.
  Mitigations, none built here: cap concurrent GETs, give reads their own small pool or a read replica,
  set `idle_in_transaction_session_timeout`. The real fix is cursor pagination in the contract
  (`?after=<id>&limit=`), which keeps every response and transaction short; it changes the contract, so
  it was not made here.
- **The 1e13 balance limit.** It is part of `V1`; if you ran a version that still had it in a separate
  `V2` migration, remove the local database first (`docker compose down -v`), because `V1` changed.
  Once a single deposit would cross the limit, every monthly posting fails as a
  whole until someone intervenes; alert on balances approaching it. The lasting fix is the decimal domain
  described above.
- **Dependencies.** An OSV scan (Dec 2026) found HIGH and CRITICAL advisories in versions managed by
  Spring Boot 3.5.16; Tomcat, Jackson, the PostgreSQL driver, commons-lang3 and the Log4j API are pinned
  to patched versions in `pom.xml`. Two CRITICAL advisories in `spring-webmvc` 6.2.19 (SSE fragment
  rendering, `XsltView`) are fixed only in Spring Framework 7; this service uses neither feature. Next
  step: move to Spring Boot 4 and drop the overrides.
- **`days` is static.** A real system would derive it from an opening date and a value date.
- Not in scope: authentication, input validation, observability (metrics on run duration and row
  counts), and a scheduler for the monthly run.
