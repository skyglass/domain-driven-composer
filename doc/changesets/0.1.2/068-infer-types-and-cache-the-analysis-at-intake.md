# GH-68 Infer Types and Cache the Analysis at Intake

**Milestone:** OS-1

## Goal

Refuse at intake an expression whose type PostgreSQL certainly cannot assign to its column, and keep the analysis fast with a cache per statement shape, measured by a JMH benchmark, with metrics per check (review of the reference setup, maintainer, 2026-12-08).

## Design (confirmed with the maintainer, 2026-12-14, G1 to G6)

* **The assignment rule from the catalog (G1):** the cached structure of a relation carries each column's type, and the
  catalog login reads `pg_cast` and `pg_type` once per reference, cached like the structures. A typed expression is
  refused with `42804` only when its type is not the column's type, has no assignment or implicit cast to it, and the
  column is not of a string type, which takes every type by I/O conversion. Measured on PostgreSQL 18 (2026-12-14):
  `true`, `now()`, `1`, `'abc'::text`, and `'1'||'2'` into a numeric, boolean, or date column get `42804` at compile
  time, also in an `UPDATE` of an empty table; any type goes into `text`, `1.5` into `integer`, `now()` into `date`.
* **Literals checked by their column's input syntax (G2):** an untyped literal is converted at run time, so its value
  decides. It is refused only where the answer is the same in every session: integer types and `numeric` (syntax
  `22P02`, range `22003`), `boolean`, `uuid`, and `jsonb` (`22P02`), `varchar(n)` and `char(n)` length (`22001`).
  Dates, times, and intervals depend on `DateStyle` and the time zone, and pass.
* **Inference:** one pass over literals, typed literals, `CAST` and `::`, arithmetic, `||`, and columns of known
  relations; function results, `INSERT ... SELECT`, `CASE`, arrays, and composite columns pass unjudged.
* **The analysis cache by exact text (G3, ADR-209):** bounded by `sgc.gateway.intake.analysis-cache-size`; a statement
  longer than `sgc.gateway.intake.analysis-cache-max-statement-length` (4096) is parsed every time and never kept. It
  holds only the parse result, which needs no invalidation and stays per instance (ADR-52); the checks against the
  structures and the literals run on every statement.
* **Bound parameter values (G4)** are checked in `buffer-asynchronous-writes-of-a-schema-in-the-gateway`, which sees them.
* **The budget (G5, ADR-209):** p99 below 1 ms for a cached text and below 5 ms for a new 10 KB statement, measured by a
  JMH benchmark tagged `Benchmark`, with JMH in test scope, run on demand and never in CI.
* **Codes and metrics (G6):** `42804` with `E-SGC-91`; a literal its column cannot take with `E-SGC-92`; the checks
  `type` and `value` of `sgc.intake.refused`; `sgc.intake.analysis.cache{result=hit|miss}` and the timer
  `sgc.intake.analysis.time`.
* **Security:** availability (the analysis stays bounded, ADR-207, ADR-209); no value of a write appears in a log or a
  metric, only the column it was meant for.

## Dependencies

* `check-buffered-writes-against-cached-structures-at-intake`

## Demo Slice (Rewind Bank)

A deposit whose amount is text that is not a number is refused at intake; a thousand identical deposits are analysed once.

## Acceptance Criteria

* A typed expression PostgreSQL cannot assign to its column is refused with `42804` naming the column, and every
  assignable one, and every expression the inference cannot type, is accepted.
* A literal its column's input syntax certainly refuses in every session is refused with PostgreSQL's SQLSTATE
  (`22P02`, `22003`, `22001`), naming the column and not the value; a date or time literal passes.
* A comparison test runs each refused example on PostgreSQL, which refuses it with the same SQLSTATE, and runs the
  accepted ones.
* A statement text is parsed once and then served from the bounded cache; a statement longer than the limit is never
  kept.
* The JMH benchmark shows ADR-209's budget, and the metrics count the refusals per check, the cache's hits and misses,
  and the analysis time.
* ADR-209 is `draft` with its evidence.

## Tasks

- [x] Extend the scenarios of `req~intake-validation~1` and the `dom` item of the intake validation.
- [x] Read column types and the assignment casts with the catalog login; cache them with the structures.
- [x] Write the type inference and the literal checks in the domain service.
- [x] Write the analysis cache by text, its metrics, and the comparison test with PostgreSQL.
- [x] Add JMH in test scope (Grype), and the benchmark tagged `Benchmark`.
- [x] Run the product discovery review before committing a visible change.
- [x] Run `scripts/local-ci.sh --affected`, and Sonar in the final pre-merge check; record the acceptance evidence.

## Trace Targets

* `req~intake-validation~1` (new scenarios)
* `dsn~intake-refuses-only-what-the-database-certainly-refuses~1` (ADR-208)
* `dsn~bounded-statement-analysis~1` (ADR-209, proposed, promoted to draft by this issue)

## Planning Audit

Overall: PASS

Sources read: `AGENTS.md`, `PLAN.md`, `doc/design/open_issues.md` (none), this changeset, GH-66's changeset, ADR-52,
ADR-207, ADR-208, `req~intake-validation~1`, `buffer-asynchronous-writes-of-a-schema-in-the-gateway`, the reference
project's changeset of the same issue, the probe on PostgreSQL 18 of 2026-12-14.

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | each criterion becomes scenarios of `req~intake-validation~1`, the comparison test, the benchmark, or ADR-209 | |
| trace-targets-exist | REQUIRED | PASS | the requirement and ADR-208 exist; ADR-209 is written as proposed | |
| dependencies-done | REQUIRED | PASS | `check-buffered-writes-against-cached-structures-at-intake` is merged (GH-66) | |
| open-questions-resolved | REQUIRED | PASS | G1 to G6 confirmed by the maintainer | |
| scope-stays-in-bounds | FLAG | PASS | bound parameter values go to `buffer-asynchronous-writes-of-a-schema-in-the-gateway` (G4) | |
| failure-paths-tested | FLAG | PASS | the catalog cannot answer (unknown passes), session-dependent literals pass, long statements are never cached | |
| scales-without-architecture-change | FLAG | PASS | the cache is derived and per instance (ADR-52) | |
| events-stay-the-source-of-truth | FLAG | PASS | no state of its own; everything is derived from the text and the catalog | |
| built-as-the-gateways-own-client | FLAG | PASS | phase 1: no aggregate state is added | |

Product review: SUGGEST, applied - the demo slice holds only with the literal checks (G2), which are now in scope.

## Acceptance Evidence

| Acceptance criterion | Evidence | Status |
|---|---|---|
| A typed expression PostgreSQL cannot assign is refused with `42804` naming the column; assignable and untyped ones pass | scenarios `refuses-an-expression-its-column-cannot-take~1` (use case) and the domain scenarios `refuses-an-expression-its-column-cannot-take~1` and `passes-an-expression-its-column-takes-or-it-cannot-type~1` (`IntakeValidationDomainServiceDomainAcceptanceTest`, 111 domain scenarios green); `PostgresqlValueExpressionsTest` (33) | Verified |
| A literal certainly refused in every session is refused with `22P02`, `22003`, `22001`, naming the column and not the value; a date passes | scenario `refuses-a-literal-its-column-cannot-read~1` (gateway, `the refusal does not contain "eleven"`), domain scenarios `refuses-a-literal-its-column-cannot-read~1` and `passes-a-literal-its-column-may-read~1`; `PostgresqlLiteralSyntaxTest` (51) | Verified |
| PostgreSQL refuses each refused example with the same SQLSTATE and runs the accepted ones | `IntakeValidationComparisonIT` (45 examples, 25 new) and `PostgreSQL refuses the same statement directly` in both new use-case scenarios; `PostgresqlStructureCatalogIT` reads the types, domains, and casts | Verified |
| A text is parsed once, served from the bounded cache; a longer one is never kept | scenario `parses-a-statement-text-once~1` (1 miss, 2 hits); `AnalysisCacheTest` (4: hit and miss, LRU bound, length limit, concurrency) | Verified |
| The JMH benchmark shows ADR-209's budget; metrics count refusals per check, cache hits and misses, analysis time | `StatementAnalysisBenchmarkTest` (`Benchmark`, forked JMH): p99 0.1 µs cached (budget 1 ms), 1.58 ms for a new 10 KB statement (budget 5 ms), load average 4.3; `sgc.intake.refused{check=type,value}`, `sgc.intake.analysis.cache{result}`, `sgc.intake.analysis.time` | Verified |
| ADR-209 is `draft` with its evidence | `Status: draft`, `Needs: impl, utest`; `[impl ->]` on `AnalysisCache.analysis`, `[utest ->]` on `AnalysisCacheTest` and the benchmark | Verified |

Checks: `scripts/local-ci.sh --affected` (verify 322 s, every test green; the coverage gate failed at 88.4%), then
after tests for the plugin's literal and type spellings, the cached rules, and the grammar's constructor, the targeted
recheck: a fresh `clean verify` of the affected unit tests with the trace and 28 architecture tests green, the coverage
gate 94.4% of the 11 changed classes, Grype with no vulnerabilities, and `git diff --check`. Sonar in the final
pre-merge check: 22 code smells of this change fixed, then 0 issues and 0 hotspots, the maintainability at its
baseline, the quality gate OK, and the coverage 94.6%.
