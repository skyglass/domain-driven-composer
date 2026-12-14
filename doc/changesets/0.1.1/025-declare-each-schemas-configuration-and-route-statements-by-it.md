# GH-25 Declare Each Schema's Configuration and Route Statements by It

**Milestone:** OS-1

## Goal

Settle how the gateway routes each statement by the configuration of the schemas it names, before the clients' paths
are built on it: one domain rule decides every route, and every later path (the pass-through, the buffer, replication)
adds its route to that rule instead of deciding on its own. The configuration is a plain table of the configuration
database in phase 1; declaring it with SQL through the gateway follows in `declare-gateway-schemas-with-sql`, right
after the pass-through (gap review G1, maintainer, 2026-12-09, after the reference project's order).

## Design (proposed, to be confirmed with the maintainer)

* **The configuration (G2):** `ddc_gateway_schema(schema_name, mode, reference, declared_by, declared_at)` in the
  configuration database, created by the gateway's Flyway migration, with the mode `PASS_THROUGH` in this issue; every
  change also writes a row of `ddc_gateway_schema_audit` (who, when, before, after). Tests and Rewind Bank's fixtures
  write their rows directly until `declare-gateway-schemas-with-sql`. Phase 1 of the build order: plain tables instead
  of the schema-declaration aggregate, which `move-the-gateways-configuration-onto-composer-aggregates` brings in
  phase 3 (ADR-77).
* **The rule (G3):** `StatementRouterDomainService`, a domain service, decides each statement's route from two inputs: the modes of
  the schemas it names (an undeclared schema is `PASS_THROUGH` to the default reference) and the transaction's write
  mode (`/* ddc: async */` or `/* ddc: sync */`, `buffer-asynchronous-writes-of-a-schema-in-the-gateway`). Routes:
  `PASS_THROUGH`, `BUFFER`, `REPLICATE`, `REFUSE`. Only `PASS_THROUGH` has its path in this issue; any other route is
  refused with an error code whose mitigation names the issue that adds the path (`buffer-asynchronous-writes-of-a-schema-in-the-gateway`,
  `replicate-a-replicable-schema-to-a-subscriber-database`). The rule for a statement that names schemas of different
  modes comes with the first issue that adds a second mode (maintainer, 2026-12-08). A new ADR records the one rule.
* **The statement analysis (R1, maintainer, 2026-12-09, after the reference project's grammar):** the PostgreSQL
  plugin's own ANTLR grammar (`ddc-database-postgresql`) recognizes the statement forms the router needs: `INSERT`,
  `UPDATE`, `DELETE`, `MERGE`, `COPY`, `SELECT` with joins, CTEs, and subqueries, and the names of `CREATE`, `ALTER`,
  `DROP`, and `TRUNCATE`, quoted identifiers included. It sits behind the database-neutral port `StatementAnalyzer` in
  `ddc-database-spi`, which answers the schemas a statement names (an unqualified name belongs to the session's
  `search_path`). A statement outside the grammar is `UNRECOGNIZED` and passes through by the session's `search_path`
  schema, so the grammar is conservative by construction. The extension statements of `declare-gateway-schemas-with-sql`
  and the checks of `check-buffered-writes-against-cached-structures-at-intake` extend the same grammar (ADR-66,
  ADR-178).
* **Every instance at once (G4):** each transaction reads the modes of its schemas from `ddc_gateway_schema`, an
  indexed read, with no cache in phase 1, so a change routes the next transaction on every instance (ADR-52).
* **Visible (G4):** a counter `ddc.gateway.statement.route`, tagged with the route and the schema.
* **Security:** touches `accountability_compliance_and_auditability.md` (the audit rows of every change); no new threat.

## Dependencies

* `adopt-the-spring-platform-and-the-general-architecture-tests`

## Demo Slice (Rewind Bank)

The demo's fixtures configure `accounts`, `transfers`, and `reporting` as `PASS_THROUGH` schemas in
`ddc_gateway_schema`.

## Acceptance Criteria

* The scenarios of `req~route-each-statement-by-its-schemas-configuration~1` pass: a statement on a configured
  schema and one on an undeclared schema route `PASS_THROUGH` to their reference; a route whose path does not exist yet
  is refused with an error code that names the issue adding it; a change of the configuration routes the next
  transaction on every instance; a statement outside the grammar passes through by the session's `search_path`.
* Every change of the configuration has its audit row.
* `ddc.gateway.statement.route` counts each route by schema.
* The demo slice's documents or generated artifacts exist and are traced.

## Tasks

- [x] Specify the requirement and its scenarios (`@pending` first), and the rules of `StatementRouterDomainService` (`dom~` item).
- [x] Write the grammar and `StatementAnalyzer` with one test per statement form and one per `UNRECOGNIZED` case.
- [x] Write the configuration tables, `StatementRouterDomainService`, and the counter; write the ADR of the one rule.
- [x] Document the configuration and the routes in the user guide.
- [x] Run the product discovery review before committing a visible change.
- [x] Run `scripts/local-ci.sh --affected --sonar`; record the acceptance evidence.

## Trace Targets

* req~route-each-statement-by-its-schemas-configuration~1, written at the start of this issue
* dsn~one-statement-router-decides-every-route~1
* dsn~postgresql-grammar-behind-a-statement-analyzer~1

## Acceptance Evidence

| Acceptance criterion | Evidence | Status |
|---|---|---|
| The scenarios of `req~route-each-statement-by-its-schemas-configuration~1` pass | `GatewayCucumberIT`, 10 scenarios with the 9 of `statement-route-resolver` (pass-through to the schema's and the default reference, the session's schema, `E-DDC-20` for `BUFFER` and `REPLICATE`, a statement outside the grammar on a pass-through and a buffered schema, a changed configuration routing the next statement), `[at]` tags on `StatementRouteResolverUseCaseAcceptanceTest`; `DomainClassCucumberTest`, the 11 scenarios of `dom~statement-router-domain-service~1` (`E-DDC-21` included); `PostgresqlStatementAnalyzerTest`, 63 tests of the grammar (`UNRECOGNIZED` included, ADR-178); `StatementRouterArchitectureTest` (ADR-177); passed on 2026-12-09 in `scripts/local-ci.sh --affected --sonar` and its recheck: 93.9% unit coverage of the 17 changed classes, Sonar without issues or hotspots, Grype clean | Verified |
| Every change of the configuration has its audit row | the scenario "Route the next statement by a changed configuration, and audit the change" reads `- -> PASS_THROUGH, PASS_THROUGH -> BUFFERED` from `ddc_gateway_schema_audit`, written by `JdbcSchemaConfigurations` in the same statement as the change; passed on 2026-12-09. Holds for every change through the gateway; a DBA's direct write to the table, the only way until `declare-gateway-schemas-with-sql`, is not audited (user guide) | Verified |
| `ddc.gateway.statement.route` counts each route by schema | the first scenario and Rewind Bank's check the counter's rise by route and schema; `MicrometerRouteCounterTest` and `StatementRouteResolverUseCaseTest` (one count per schema, refusals under their route); passed on 2026-12-09 | Verified |
| The demo slice's documents or generated artifacts exist and are traced | the scenario "Route Rewind Bank's statements by its schema configurations" configures `accounts`, `transfers`, and `reporting` as `PASS_THROUGH` on `rewind-bank` and routes a transfer, `[at]`-traced; passed on 2026-12-09 | Verified |

## Planning Audit

Overall: PASS

Sources read: `AGENTS.md` (build order), `PLAN.md`, this changeset and its gap review (G1 to G4, maintainer,
2026-12-09), `doc/design/architecture_decisions.md` (ADR-52, ADR-66, ADR-77, ADR-173, ADR-177),
`doc/changesets/0.1.1/027-pass-postgresql-statements-through-with-the-clients-own-login.md`,
`doc/backlog/012.1-declare-gateway-schemas-with-sql.md`, `doc/backlog/014.7-buffer-asynchronous-writes-of-a-schema-in-the-gateway.md`,
`doc/backlog/041-move-the-gateways-configuration-onto-composer-aggregates.md`, and the reference project's issue that
settled its routing over a schema configuration, with its acceptance evidence (`follow-the-reference-project`).

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | each criterion becomes a scenario of `req~route-each-statement-by-its-schemas-configuration~1` (first task, before code), the audit and the counter included | |
| trace-targets-exist | REQUIRED | PASS | ADR-177 and ADR-178 (the grammar, R1 of the synchronization with the reference project) exist; the requirement is written by the first task, step 1 of the reconciliation sequence | |
| dependencies-done | REQUIRED | PASS | GH-4 is done | |
| open-questions-resolved | REQUIRED | PASS | `open_issues.md` is empty; G1 to G4 confirmed | |
| scope-stays-in-bounds | FLAG | PASS | the SQL statements moved to `declare-gateway-schemas-with-sql`; the mixed-mode rule waits for the second mode | |
| failure-paths-tested | FLAG | PASS | a route without its path is refused with an error code; a change routes the next transaction | |
| scales-without-architecture-change | FLAG | PASS | every transaction reads the table, no instance-local copy (ADR-52) | |
| events-stay-the-source-of-truth | FLAG | PASS | phase 1 by the maintainer's decision: plain tables with audit rows; `041` moves them onto aggregates | |
| built-as-the-gateways-own-client | FLAG | PASS | deferred to `041` by the build order (ADR-77) | |
