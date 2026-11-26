# Analysis of the starting point

Written before any production code was changed, at upstream commit `c4ea358`.

## What exists

| Item | State |
|---|---|
| `java/pom.xml` | Plain Maven project, Java 17, JUnit 5.9 engine + AssertJ. No application framework, no Maven wrapper. |
| `org.ikigaidigital.TimeDeposit` | Mutable POJO: `int id`, `String planType`, `Double balance`, `int days`. Only `balance` has a setter. |
| `org.ikigaidigital.TimeDepositCalculator` | One method, `updateBalance(List<TimeDeposit>)`, with an `if/else` chain over plan types. Mutates every element in place. |
| `TimeDepositCalculatorTest` | One test that calls `updateBalance` and then asserts `assertThat(1).isEqualTo(1)`. It verifies nothing. |

## What is missing

- Both REST endpoints (update all balances, get all deposits) and any API contract.
- Persistence: no database, no schema, no `withdrawals` concept at all.
- An application layer, wiring, configuration, and a way to run the service.
- Any test that pins the interest behaviour. Refactoring today would be unprotected.
- An extensible interest model. A new plan means editing the `if/else` chain.

## The legacy algorithm, precisely

For each deposit:

```
interest = 0.0
if days > 30:
    student: if days < 366: interest += balance * 0.03 / 12
    premium: if days > 45:  interest += balance * 0.05 / 12
    basic:                  interest += balance * 0.01 / 12
    anything else:          nothing
balance = balance + new BigDecimal(interest).setScale(2, HALF_UP).doubleValue()
```

Observations that matter for "behaviour unchanged":

1. **The rounding works on the exact binary value of a `double`.** `new BigDecimal(double)`
   (not `BigDecimal.valueOf`) exposes the full binary expansion, so values that are
   ".xx5" in decimal are often slightly below it in binary and round **down**:
   - basic, balance 18.00: decimal interest is 0.015, the `double` is
     0.01499999999999999944…, so 0.01 is booked (a decimal implementation would book 0.02);
   - student, balance 6.00: 0.015 → 0.01 is booked;
   - premium, balance 18.00: 0.075 → 0.07 is booked;
   - basic, balance 6.00: the `double` is 0.005000000000000000104…, so it rounds **up** to 0.01.
2. **The new balance is a `double` sum**, so it is not always a cent value:
   basic on 6.02 produces `6.029999999999999`; premium on 1.37 produces `1.3800000000000001`.
   Anything that stores the balance must round it back to cents.
3. **Plan matching is case-sensitive** (`String.equals`): `"Basic"` earns nothing.
4. **Operation order matters** for bit-identical results: `balance * rate / 12`
   (multiply first, then divide), with the literals `0.01`, `0.03`, `0.05`.
5. The balance is always rewritten, even when the interest is zero
   (`balance + 0.0`). For ordinary values this is a no-op.
6. `null` plan types or balances throw `NullPointerException`. Invalid input is explicitly
   out of scope, so this is neither tested nor "fixed".

## README vs code discrepancies

| README says | Code does | Decision |
|---|---|---|
| "Monthly interest", rates 1% / 3% / 5% | Annual rate divided by 12 (`balance * rate / 12`) | Follow the code: the rates are annual, interest is credited monthly. |
| Student: "no interest after 1 year" | Interest only while `days < 366` | Follow the code: a year is 365 days, day 366 is "after one year". No leap-year logic. |
| Premium: "interest starts after 45 days" | `days > 45` | Same meaning; day 46 is the first day with interest. |
| "No interest for the first 30 days" | `days > 30` | Same meaning; day 31 is the first day with interest. |
| "for any **existing** plans" | Rule hard-coded before the plan switch | The rule is applied to all three current plans; a future plan may opt out. |
| Balance is "Decimal" | `Double` in the domain | Keep `Double` in the domain (no breaking change), `DECIMAL(19,2)` in the database. |
| Unknown plans not mentioned | No interest, balance unchanged | Preserve. |
| `withdrawals` table and field | No withdrawal concept in the code | Read-only in the API; no current rule uses them. |
| "updateBalance is functioning correctly" | Existing test asserts `1 == 1` | Replace the test with real characterization tests before refactoring. |
| Table names `timeDeposits`, `planType`, `timeDepositId` | n/a | Use snake_case in PostgreSQL (`time_deposits`, `plan_type`, `time_deposit_id`); see below. |

## Assumptions

1. The code is the specification of interest rules where it is more precise than the README.
2. The legacy floating-point arithmetic and rounding are the **booked** behaviour. They are
   reproduced exactly, not corrected. Correcting them is a business decision (see the
   migration path in `java/README.md`).
3. One call of the update endpoint is one interest run: every deposit is credited one
   month of interest. Calling it twice credits twice. Idempotency per accrual period is a
   documented follow-up, not part of this solution.
4. `days` is supplied data (the deposit's age). The update run does not increment it,
   because the legacy calculator does not, and nothing in the README says it should.
5. Withdrawals are informational. They do not change interest under current rules.
6. The update run must be atomic (all deposits or none) and concurrent runs must be
   serialized, because it is a financial posting.
7. Database identifiers use PostgreSQL snake_case. Unquoted camelCase would be folded to
   lowercase (`timedeposits`) anyway; quoting every identifier would be error-prone.
   The README's logical names map one to one: `timeDeposits` → `time_deposits`,
   `planType` → `plan_type`, `timeDepositId` → `time_deposit_id`.
8. Money is stored as `DECIMAL(19,2)`: two fraction digits are enough because the
   calculator rounds interest to cents.
9. Invalid input (null plan type, negative balance, unknown fields) is not handled.

## Risks to manage

- **Silent behaviour change during refactoring.** Mitigation: boundary tests plus a
  golden-master comparison with a verbatim copy of the legacy algorithm, exact `double` equality.
- **Precision.** `double` arithmetic and binary-exact rounding are not what a bank would
  design today. Mitigation: keep them (booked behaviour), document the migration path.
- **Partial or doubled postings.** Mitigation: one transaction plus a PostgreSQL advisory
  lock; doubled runs documented as an assumption with a production design for idempotency.
- **Volume.** Millions of rows must not be loaded at once. Mitigation: keyset-paginated
  chunks and JDBC batch updates.
