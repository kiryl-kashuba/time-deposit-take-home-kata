# Verification prompt

The prompt for the independent verification pass, saved for reproducibility. The machine-specific
"Step 0: environment" section (local clone paths, tool checks) and the quotes from private recruiter
correspondence (sources B–D, summarised instead) were left out, and the local output folder of the
deliverables is replaced by `[local folder]`.

Note: the prompt assumed that the integration tests had probably never run. The verification showed that
assumption was wrong: all integration tests had run against PostgreSQL in Testcontainers.

---

# Mission
You are an independent, extremely strict senior reviewer (Java/Spring, core banking) and QA engineer. A take-home solution was written by another AI session and pushed to my fork: https://github.com/kiryl-kashuba/time-deposit-take-home-kata (branch `main`). That session ran in a cloud container that most likely had NO Docker, so the Testcontainers/integration tests (`*IT`) have probably NEVER actually run.

Your job: prove, with evidence, that EVERY requirement below is met and that every line of code and documentation is correct; fix whatever is not; re-run everything; push. Assume nothing. Trust nothing that the previous session or its docs claim until you have verified it yourself. "Tests are green" is not evidence unless you saw the exact test counts, with zero skipped.

Work autonomously. Stop and ask me only if something is truly blocking (e.g. Docker is not reachable).

# Sources of requirements (ALL must be satisfied; build a checklist from every line)
A. `README.md` in upstream, at commit c4ea358. Read it line by line; every sentence is a requirement.

B–D. [Omitted: quotes from private correspondence with the recruiter. In short: a 48-hour take-home in
   the candidate's own fork; Java >= 17; AI use allowed; ambiguities resolved with stated assumptions;
   tests first with boundary cases (e.g. 29/30/31 for a 30-day limit) and no heavy mocking; clean
   layering without over-engineering; every generated line reviewed; scalability (extensible rules and
   runtime behaviour with millions of deposits) as the main evaluation criterion.]

E. Banking domain (critical): money correctness, rounding, atomicity of the balance posting, no double-crediting under concurrency, the idempotency story, precision risks, auditability of assumptions.

F. The original build prompt in `docs/ai/initial-prompt.md`. Check that each of its rules was actually followed.

# Phase 1: build and tests, with hard evidence
1. Run `mvnw clean verify` from the clean clone. Then go through every report file in `target/surefire-reports` and `target/failsafe-reports` and report per class: tests run, failures, errors, skipped.
   - Skipped must be 0.
   - Every `*IT` class must appear and must actually have run against a real PostgreSQL container. Prove it from the Testcontainers log lines.
   - If any test is disabled, conditional on Docker (`disabledWithoutDocker` or similar), `@Disabled`, or excluded from surefire/failsafe, that is a FAIL to fix.
2. Run the full suite 3 times in a row to detect flaky tests, especially the concurrency test. All runs must be green.
3. JaCoCo: open the report. List any uncovered lines in the domain and application layers and decide for each whether a meaningful test is missing.
4. Mutation testing: temporarily add PIT (pitest-maven with the JUnit 5 plugin) and run it on the domain (the interest policies and `TimeDepositCalculator`). Every surviving mutant is either killed by a new meaningful test or justified in the report. Do not commit PIT unless it adds clear value; if you keep it, document it.
5. Verify that every commit is atomic and green: check out each of the solution commits (from d64f76b to HEAD) in a temporary git worktree, run at least `mvnw -q test` on each, and record the results. A commit that does not compile or is red is a finding; report it and do NOT rewrite history to fix it.

# Phase 2: hard constraints, each proven with a command and its output
1. `git diff c4ea358 HEAD -- java/src/main/java/org/ikigaidigital/TimeDeposit.java` is EMPTY, or the diff is provably non-breaking. Same package, class name, constructor, getters and setter.
2. `TimeDepositCalculator` keeps:
   - its package and class name;
   - a public no-arg constructor;
   - the exact signature `public void updateBalance(List<TimeDeposit>)`;
   - in-place mutation.
3. Behaviour is bit-for-bit identical to the legacy algorithm:
   - Confirm `LegacyTimeDepositCalculator` in test sources is a VERBATIM copy of the upstream code at c4ea358: diff the method bodies.
   - Confirm the golden-master grid is large: all plans plus an unknown plan, days 0..800, many balances including 0, very large values and values that hit HALF_UP .xx5 rounding. It must assert exact double equality.
   - Add any missing cases.
4. Exactly TWO HTTP endpoints exist. Prove it three ways:
   - the OpenAPI paths in `time-deposits.yaml`;
   - a grep for all request mappings;
   - at runtime, Spring's mappings (actuator mappings if present, or a test or log that lists them).
   Swagger UI and the api-docs URLs are documentation, not endpoints; state that assumption. No other controllers or endpoints may exist.
5. The GET response schema matches the README exactly: `id`, `planType`, `balance`, `days`, `withdrawals` (each withdrawal: `id`, `amount`, `date`). Check the field names, types, date format and money format in the contract AND in a real JSON response.
6. The DB schema matches the README:
   - `timeDeposits` with `id` (PK, integer), `planType` (required string), `days` (required integer), `balance` (required decimal);
   - `withdrawals` with `id` (PK), `timeDepositId` (required FK), `amount` (required decimal), `date` (required date).
   Verify on the real container: query `information_schema` and the constraints, check DECIMAL precision and scale, NOT NULL, FK and the index on the FK. If the names were mapped (e.g. snake_case), confirm the mapping is justified in the docs.
7. Invalid-input handling is not required. Flag anything built for it that is unnecessary complexity, but keep what protects money correctness and justify it.
8. Only the `java/` folder changed among the language folders. Prove it with `git diff --stat c4ea358 HEAD`.

# Phase 3: interest rules and banking correctness
1. Independently re-derive the rules from the upstream code and check every policy class against them:
   - no interest while days <= 30, for every plan;
   - basic: 1%/12;
   - student: 3%/12 only while days < 366;
   - premium: 5%/12 only when days > 45;
   - unknown plan: unchanged balance;
   - interest rounded with `new BigDecimal(double).setScale(2, HALF_UP)`, then added as a double.
   Verify the boundary tests exist for 29/30/31, 45/46 and 365/366 for EACH plan where relevant, with descriptive names.
2. Money at the boundaries:
   - BigDecimal and DECIMAL in the DB and JSON;
   - no float or double in persistence or the JSON mapping;
   - the double↔BigDecimal conversion is explicit, with scale 2 and HALF_UP, and documented.
   Write a test with balances where double representation matters (e.g. 0.1 + 0.2-like values, 1234567.89, 9999999999999.99) and confirm that persisted and returned values are exact to the cent.
3. Atomicity: prove that a failure in the middle of a multi-chunk posting rolls back ALL deposits. The test must really inject a failure in a later chunk and assert that no balance changed.
4. Concurrency: prove that two (and also 5) concurrent update calls produce exactly the same balances as the same number of sequential calls. Check the locking mechanism (advisory lock / row locks) for correctness and deadlock risk, and check that the lock is transaction-scoped and always released.
5. The idempotency limitation (calling the endpoint twice credits twice) is stated as an assumption, together with the production solution (an interest-run ledger keyed by period, an idempotency key), without adding endpoints.
6. The withdrawals design allows a future rule that uses withdrawals without a rewrite. Explain how in the report.

# Phase 4: scalability, measured rather than claimed
1. Extensibility proof: on a throwaway branch (NOT pushed), add a new plan "vip: 7% annual, only after 60 days" and record exactly which files had to change. Only one new class plus its registration is acceptable; the calculator and the other policies must be untouched. Then delete the branch. Put the result in the report.
2. Load test, against the real PostgreSQL container, with a throwaway test or script that is not committed unless useful:
   - Seed at least 1,000,000 time deposits and about 2,000,000 withdrawals.
   - Run the update-all with a small heap, e.g. `-Xmx256m`. It must complete without an OutOfMemoryError. Record the duration and peak heap.
   - Call GET-all with the same data, report what happens to memory and time, and say honestly whether returning all rows as one JSON array is a scalability risk. If it is, the README must document the evolution path (streaming, pagination) without breaking the schema or adding endpoints. Improve the implementation if that is possible within the constraints, e.g. streaming serialization or chunked reading.
3. No N+1: enable SQL logging or count the statements with a datasource proxy in a test. Prove that the number of queries for GET-all does not grow per deposit, and that update-all uses keyset pagination and JDBC batch updates. Paste the evidence.
4. Check the chunk-size configuration, the transaction length trade-off (one long transaction vs per-chunk commits) and the lock duration. They must be justified and documented, with the production alternative described.

# Phase 5: architecture and code quality, every file
Review EVERY file in `java/` line by line: main, test, resources, pom.
- Hexagonal boundaries:
  - The domain has no Spring or JDBC imports.
  - The application depends only on the domain and its ports.
  - The adapters depend inward.
  - The ArchUnit test really enforces this: break a rule temporarily to see it fail, then revert.
- SOLID, single responsibility, no duplication, no over-engineering. Every abstraction must earn its place; list any that do not, and simplify them.
- Dead code: unused classes, methods, fields, imports, config properties, dependencies in the pom (check with `mvnw dependency:analyze`). No TODOs, no commented-out code.
- Naming, immutability where sensible, null-safety, no swallowed exceptions, logging appropriate for a bank (no sensitive data in logs).
- Test quality:
  - No test only asserts that a mock was called.
  - No redundant tests.
  - Every test has a clear name and purpose and could catch a real defect.
  - Remove or rewrite the weak ones.
- The build: Java 17 target; dependency versions are current and stable; nothing has a known critical CVE (run a quick check, e.g. the OWASP dependency-check plugin, or at least review the versions); and the Maven wrapper works on Windows and Unix.

# Phase 6: run it like the reviewer will
Follow `java/README.md` LITERALLY, step by step, from the clean clone on this Windows machine:
1. Start Postgres with compose and run the app with the `local` profile.
2. Open Swagger UI at the documented URL and confirm it loads and shows exactly the 2 operations.
3. Call GET: the sample data comes back with the correct schema.
4. Call the update endpoint, then GET again. Recompute EVERY sample deposit's new balance by hand (show the arithmetic in the report) and confirm it matches, including the deposits that must NOT change (<= 30 days, student >= 366 days, premium <= 45 days, unknown plan).
5. Run every curl example in the README exactly as written, on Windows: PowerShell and cmd quoting issues count as bugs, so give working variants.
Every instruction that does not work verbatim is a bug to fix in the docs.

# Phase 7: documentation accuracy
Every claim in the root `README.md` Solution section, `java/README.md`, `docs/ANALYSIS.md`, `docs/AI_ASSISTED_DEVELOPMENT.md`, `CLAUDE.md`, `.claude/agents/code-reviewer.md` and `.claude/settings.json` must be TRUE for the final code.
- Check each statement against the code: test names, counts, class names, URLs, commands, assumptions.
- Remove or fix anything stale or untrue.
- Specifically, `docs/AI_ASSISTED_DEVELOPMENT.md` must honestly describe:
  - the tools: Claude Code, the model, the cloud session for the build and the local session for this verification;
  - the harness: CLAUDE.md, the review subagent, the prompts;
  - which parts were AI-assisted and why;
  - how the output was verified, including this verification pass and its evidence.
  Do NOT claim that I personally reviewed every line. Write that the human review is mine to do before the live session; I will update that sentence myself.
- README requirement 6: confirm that the AI setup is practical and reproducible, i.e. that someone could rerun it from the docs.
- Every assumption appears both in a code comment where relevant and in the README Assumptions list. Cross-check them both ways.
- The submission instructions in the README ("how to trigger the endpoints using the Swagger contract") are clear and correct.

# Phase 8: fix, re-verify, push
- Fix every real finding with small atomic Conventional Commits. Each commit compiles and is green.
- Do NOT rewrite existing history.
- After all fixes, re-run the complete Phase 1 (clean verify, with report counts and zero skipped) and Phase 6 (manual run) from a fresh clone of the pushed state.
- Push to `origin main` only, and confirm that the remote HEAD equals the local HEAD.

# Deliverables
1. `VERIFICATION_REPORT.md` in [local folder] (NOT committed). It contains:
   a) an overall verdict: READY / NOT READY;
   b) a requirements traceability table with one row per requirement from sources A–F: Requirement | Where implemented (file:line) | How verified (command/test) | Evidence | PASS/FAIL;
   c) the test evidence: per-class counts for unit + IT and 3 runs, the JaCoCo numbers, PIT results, and the per-commit green check;
   d) the scalability evidence: the extensibility diff, the load test numbers, the query counts;
   e) the hand-computed sample balances;
   f) every finding: severity, fix commit, or justification if not fixed;
   g) the remaining risks, honestly stated.
2. Regenerate `INTERVIEW_NOTES.md` next to the report, also NOT committed and NOT pushed, up to date with the final code. Include:
   - a 5-minute walkthrough script;
   - each design decision with the alternatives considered;
   - the banking risks;
   - exactly how to add the "vip" plan live, step by step;
   - how to answer "how does this scale to 50M deposits?";
   - the 20 most likely interviewer questions with short answers;
   - a list of every file, with one line on what it does.
3. A final chat summary: verdict, number of findings fixed, links to the commits, and anything I must do myself before sending the link.
