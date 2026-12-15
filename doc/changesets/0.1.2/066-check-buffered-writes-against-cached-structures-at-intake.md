# GH-66 Check Buffered Writes against Cached Structures at Intake

**Milestone:** OS-1

## Goal

Refuse at intake the asynchronous writes that PostgreSQL would certainly refuse, before the gateway answers them: an unknown table, column, or function, wrong function arguments, and an ambiguous column name, checked with only the parse tree and the cached table structures (review of the reference setup, maintainer, 2026-12-08).

## Design (gap review G1 to G5, maintainer, 2026-12-14: "confirm all", after the reference project)

* **The certainty rule (ADR-208):** a check refuses only what PostgreSQL certainly refuses, with PostgreSQL's own
  SQLSTATE; whatever the analysis cannot resolve (CTEs, subqueries, `LATERAL`, an unknown construct, an unknown search
  path) passes, and PostgreSQL decides at apply.
* **The checks:**

  | Check | Refused when | SQLSTATE |
  |---|---|---|
  | unknown table | no relation of that name in the named schema, or on the session's search path | `42P01` |
  | unknown column | no column of that name in the tables of the statement's plain `FROM`/`JOIN` list or its target | `42703` |
  | unknown function, wrong number of arguments | no function of that name on the search path accepts that number of arguments, defaults and `VARIADIC` counted | `42883` |
  | ambiguous column | an unqualified name matches columns of several tables in a plain `FROM`/`JOIN` list; a column merged by `USING` or `NATURAL` is not ambiguous | `42702` |

  Argument types and type inference belong to `infer-types-and-cache-the-analysis-at-intake`. An unqualified name
  resolves through the session's `current_schema` and search path, which the relay already tracks.
* **The answer (ADR-48):** PostgreSQL's SQLSTATE, with an `E-SGC-` code, the statement's position, the name, and a
  mitigation in the message, so a client written for PostgreSQL behaves as it would there. A metric counts refusals per
  check (`sgc.intake.refused{check}`).
* **The structure cache:** the tables, columns, and functions of each reference, read from `pg_catalog` with the DBA's
  catalog login, which has `CONNECT` only and no data rights (ADR-206), through a secret reference. It loads in the
  background at startup without delaying the start or failing it. It is derived, never a source of truth (ADR-52), and
  no event records it before phase 3.
* **Never a wrong refusal from a stale cache (G2):** a name the cache does not know starts a refresh of that table or
  function, and the request waits for it at most `sgc.gateway.intake.metadata-wait` (1 s); it is refused only when the
  current catalog does not know the name either. One refresh per name runs at a time and its waiters share it; a name
  the catalog does not know is remembered for `sgc.gateway.intake.unknown-name-ttl` (10 s), so a repeated typo reads
  nothing. DDL through the gateway invalidates the schema's entries at once, on every instance at its next check; a
  periodic check catches DDL the DBA ran directly.
* **The nesting limit (ADR-207):** a scan of the tokens counts nesting before the parser runs, for every statement the
  analyzer sees, and refuses a statement deeper than `sgc.gateway.intake.max-expression-depth` with `54001`; the default
  is measured against the configured stack, minus a margin.
* **Where it runs before buffering exists (G5):** the checks run at intake for a buffered schema's writes, before the
  router's current answer that buffering comes with `buffer-asynchronous-writes-of-a-schema-in-the-gateway`; every other
  statement passes through unchanged, and PostgreSQL still decides.
* **Phase 1 of the build order** (maintainer, 2026-12-09): no dependency on `order-client-transactions-in-partitions-of-their-aggregate-roots`, which come with event sourcing in phase 3.
* **Security:** `tier_segregation_and_trusted_operator_boundary.md` (the catalog login, ADR-206) and
  `availability_and_failure_handling.md` (the nesting limit, ADR-207); a refusal reveals no more than PostgreSQL's own
  answer would.

## Dependencies

* `pass-postgresql-statements-through-with-the-clients-own-login`

## Demo Slice (Rewind Bank)

Rewind Bank's teller writes to the buffered schema `transfers`: an insert that names an unknown column of
`transfers.transfer` is refused at intake with PostgreSQL's `42703`, and nothing is buffered; a valid one gets the
router's current answer.

## Acceptance Criteria

* Each check of the table refuses its case at intake with PostgreSQL's SQLSTATE, an error code, and a mitigation, and
  accepts every statement PostgreSQL would accept: a comparison test runs every refused example on real PostgreSQL,
  which refuses it with the same SQLSTATE, and every accepted example, which runs.
* A statement the analysis cannot resolve passes through unchanged.
* A column the DBA added directly is accepted at once: the unknown name is looked up in the catalog before any refusal;
  DDL through the gateway invalidates the schema's cached structures before the next check.
* A statement nested deeper than the limit is refused with `54001` before the parser runs, on every path the analyzer
  serves.
* The catalog login reads structures and no row; the DBA's setup in the user guide creates it.
* The demo slice: the teller's insert that names an unknown column of `transfers.transfer` gets `42703`, a valid one the
  router's current answer.

## Tasks

- [x] Write the requirement and the scenarios of the intake checks, and promote ADR-206, ADR-207, and ADR-208.
- [x] Write the structure cache with its refresh on an unknown name, the checks, the nesting limit, and the metric.
- [x] Write the comparison test against PostgreSQL, the catalog login's DBA fixture, and the user guide's setup.
- [ ] Run the product discovery review before committing a visible change.
- [ ] Run `scripts/local-ci.sh --affected`, and Sonar in the final pre-merge check; record the acceptance evidence.

## Trace Targets

* the requirement of the intake checks, written at the start of this issue
* `dsn~catalog-login-without-data-rights~1`
* `dsn~statement-nesting-limit-before-parsing~1`
* `dsn~intake-refuses-only-what-the-database-certainly-refuses~1`

## Planning Audit

Overall: PASS

Sources read: `AGENTS.md`, `PLAN.md`, `doc/design/open_issues.md`, this changeset,
`buffer-asynchronous-writes-of-a-schema-in-the-gateway`, `infer-types-and-cache-the-analysis-at-intake`, ADR-48, ADR-52,
ADR-149, ADR-178, ADR-182, the security assessment's documents on tier segregation and availability,
`PostgresqlStatementAnalyzer`, `StatementRouterDomainService`, the reference project's changesets of its intake checks.

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | each criterion becomes a scenario of the requirement written first; the ADRs carry the rest | |
| trace-targets-exist | REQUIRED | PASS | ADR-206 to ADR-208 exist; the requirement is the first task | |
| dependencies-done | REQUIRED | PASS | `pass-postgresql-statements-through-with-the-clients-own-login` is done; buffering is not needed (G5) | |
| open-questions-resolved | REQUIRED | PASS | G1 to G5 confirmed by the maintainer | |
| scope-stays-in-bounds | FLAG | PASS | argument types and type inference stay in `infer-types-and-cache-the-analysis-at-intake` | |
| failure-paths-tested | FLAG | PASS | stale cache, unknown construct, catalog down at startup, nesting limit | |
| scales-without-architecture-change | FLAG | PASS | each instance keeps its own derived cache and refreshes on a miss (ADR-52) | |
| events-stay-the-source-of-truth | FLAG | PASS | the cache is derived from `pg_catalog`; no state of its own | |
| built-as-the-gateways-own-client | FLAG | PASS | phase 1: no aggregate state is added | |

## Acceptance Evidence

| Acceptance criterion | Evidence | Status |
|---|---|---|
| Each check refuses its case with PostgreSQL's SQLSTATE, an error code, and a mitigation, and accepts what PostgreSQL accepts | `IntakeValidationComparisonIT` (22 examples: 11 refused with `42P01`, `42703`, `42702`, `42883`, each refused by PostgreSQL alike; 11 accepted, each run by PostgreSQL); scenarios `scn~write-intake.intake-validator-refuses-an-unknown-table~1`, `-refuses-an-unknown-column~2`, `-refuses-an-unknown-function~1`, `-refuses-an-ambiguous-column~1` through the gateway, with PostgreSQL's direct answer; the ten scenarios of `dom~intake-validation-domain-service~1` | Verified |
| A statement the analysis cannot resolve passes through unchanged | scenario `scn~write-intake.intake-validator-passes-what-it-cannot-judge~1`; `PostgresqlStructureReferencesTest.aScopeTheGrammarCannotModelIsNotResolvable`; the domain scenarios that pass an unknown name, an unresolved scope, and a path not known in full | Verified |
| A column the DBA added directly is accepted at once; DDL through the gateway invalidates the schema's cached structures | scenario `scn~write-intake.intake-validator-accepts-a-column-added-after-caching~2` (read again once, then passes); `CachedCatalogStructuresTest.readingAgainReadsWhatWasCachedBeforeTheFirstViewOnce`, `forgettingASchemaReadsItsStructuresAgain`; `StatementForwarderUseCaseTest.aStructureChangeForgetsTheCachedStructuresOfItsSchemas` | Verified |
| A statement nested deeper than the limit is refused with `54001` before the parser runs, on every path the analyzer serves | scenario `scn~write-intake.intake-validator-refuses-a-statement-nested-too-deeply~1` (a read of a pass-through schema); `PostgresqlStructureReferencesTest.aStatementNestedDeeperThanTheLimitIsRefusedBeforeParsing`; `PluginStatementGrammar` analyzes every statement with the limit; the default 200 measured against 1200 nested brackets on the default 1 MB stack (ADR-207) | Verified |
| The catalog login reads structures and no row; the DBA's setup in the user guide creates it | `PostgresqlStructureCatalogIT.theCatalogLoginReadsStructuresButNoRow` (the login reads relations, columns, functions, and types, and its `SELECT` is refused with "permission denied"); the user guide's block `fresh-database-setup:catalog-login`, which the tests apply | Verified |
| The demo slice: the teller's insert naming an unknown column of `transfers.transfer` gets `42703`, a valid one the router's current answer | scenarios `scn~write-intake.intake-validator-refuses-an-unknown-column~2` and `-accepts-a-column-added-after-caching~2` (`0A000` naming `buffer-asynchronous-writes-of-a-schema-in-the-gateway`) | Verified |

Modularity (ADR-54): the write intake depends only on the shared kernel, through the shared ports `IntakeChecks` and
`ReferenceCatalogs`; the normalized cumulative component dependency of the whole improved from 0.727 to 0.714, and the
baseline was rewritten by `ModularityMetricsTest`.
