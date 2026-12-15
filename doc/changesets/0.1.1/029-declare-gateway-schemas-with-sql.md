# GH-29 Declare Gateway Schemas with SQL

**Milestone:** OS-1

## Goal

Let the DBA or a schema's owner declare, per schema, how the gateway treats it, with SQL through the gateway, once the
gateway passes statements through (ADR-173): no file and no direct row of the configuration database declares a schema
any more (gap review G1 of `declare-each-schemas-configuration-and-route-statements-by-it`, maintainer, 2026-12-09).

## Design (confirmed in the gap review, maintainer, 2026-12-09)

* **The statements:** `CREATE GATEWAY SCHEMA <schema> [USING POSTGRESQL AT <reference>]`, `DROP GATEWAY SCHEMA
  <schema>`, and `SHOW GATEWAY SCHEMAS`; `CREATE BUFFERED SCHEMA` and `CREATE REPLICABLE SCHEMA` join the family with
  their issues. A declaration writes `sgc_gateway_schema` and its audit row
  (`declare-each-schemas-configuration-and-route-statements-by-it`).
* **Recognized by the gateway, answered in the database's protocol (G1):** the gateway's own ANTLR grammar, outside any
  plugin, recognizes its statements (ADR-66, promoted to `draft`); anything else passes through unparsed. The plugin
  hands each simple query and each `Parse` to `ProtocolSession.gatewayStatement`, which answers database-neutrally (a
  command tag, rows, or an error with its SQLSTATE and error code); the plugin writes the answer in PostgreSQL's format,
  in the simple and in the extended protocol (`ParseComplete`, `BindComplete`, `RowDescription` or `NoData`,
  `CommandComplete`), so the JDBC driver, `psql`, psycopg, and pgx all reach it. A gateway statement never reaches the
  database.
* **The owner or the DBA, as PostgreSQL decides (G2):** in the client's own session, as the reference project does,
  `SELECT current_user, pg_has_role(current_user, nspowner, 'MEMBER')`: true for the schema's owner, a member of its
  owner role, and a superuser. The SQL lives in the plugin behind a database-neutral port; a refusal answers `42501`
  with an error code and writes nothing. `current_user` is the audit's `declared_by` and `changed_by`.
* **A schema that does not exist yet (G3):** the declaration creates it in the client's own session (`CREATE SCHEMA`),
  as the reference project does, so PostgreSQL's grants decide; a refused creation answers PostgreSQL's own error.
* **Outside a transaction (G4):** the configuration database cannot join the client's transaction, so a gateway
  statement inside an open transaction is refused with `25001` and an error code whose mitigation says to run it
  outside a transaction.
* **The session's own reference (G5):** `AT` names the session's reference, or is left out to mean it; another
  reference is refused as `E-SGC-28` refuses statements on it, and an unknown one with `E-SGC-23`.
* **A drop is audited (G6):** migration `V4` makes `mode_after` and `reference_after` of `sgc_gateway_schema_audit`
  nullable (an expansion; empty means dropped).
* **Twice, or not at all (G7):** declaring a declared schema is refused with `42710` (drop it first; `ALTER` comes
  later), dropping an undeclared one with `3F000`, each with an error code.
* **Only pass-through declarations become SQL (G8):** as the reference project did (its R2), the `BUFFERED` and
  `REPLICABLE` declarations of the scenarios of `statement-forwarder` and `statement-route-resolver` stay fixture rows
  until `CREATE BUFFERED SCHEMA` and `CREATE REPLICABLE SCHEMA` come with their issues.
* **`SHOW GATEWAY SCHEMAS` (G9):** columns `schema`, `mode`, `reference`, `declared_by`, and `declared_at`, for every
  logged-in client, as nothing in them is secret. The requirement `req~declare-each-schemas-configuration~1` has two
  use cases, `schema-declarer` and `schema-lister` (ADR-23).
* Phase 1 of the build order: plain SQL tables, until phase 3 moves the declarations onto the schema-declaration
  aggregate (ADR-77).
* **Security:** touches `authentication_authorization_and_privilege.md` (PostgreSQL decides who may declare, in the
  client's own session) and `accountability_compliance_and_auditability.md` (the audit names the client's role); no new
  threat.

## Dependencies

* `declare-each-schemas-configuration-and-route-statements-by-it`
* `pass-postgresql-statements-through-with-the-clients-own-login`

## Demo Slice (Rewind Bank)

The demo's fixtures declare `accounts`, `transfers`, and `reporting` with `CREATE GATEWAY SCHEMA`.

## Acceptance Criteria

* The scenarios of `req~declare-each-schemas-configuration~1` pass with the JDBC driver: a declaration routes the next
  transaction on every instance; a declaration by a role that neither owns the schema nor administers it is refused
  with `42501` and an error code and writes nothing; a declaration creates a schema that does not exist yet; a
  declaration inside a transaction is refused with `25001`; one on another reference with `E-SGC-28`; a second one with
  `42710`; a dropped declaration falls back to `PASS_THROUGH` to the default reference, with its audit row; and
  `SHOW GATEWAY SCHEMAS` lists the declarations with their columns.
* `psql`, psycopg, and pgx declare, list, and drop a schema through the gateway (`StatementRoundTripIT`).
* Tests and Rewind Bank declare their pass-through schemas only with SQL; the `BUFFERED` and `REPLICABLE` declarations
  stay fixture rows until their issues (G8), and so does the Background of `statement-route-resolver`, which tests
  routing by configuration rows on references no session names (maintainer, 2026-12-09).
* The demo slice works at its test level.

## Tasks

- [x] Specify the requirement, its two use cases, and their scenarios (`@pending` first).
- [x] Write the gateway's grammar of its statements; promote ADR-66 to `draft`.
- [x] Add `ProtocolSession.gatewayStatement` with its database-neutral answer, and the plugin's answers in the simple
  and the extended protocol.
- [x] Write the use cases `schema-declarer` and `schema-lister`, the plugin's port for the session's role and its
  ownership, and migration `V4`; promote ADR-173 to `draft`.
- [x] Declare the pass-through schemas of the tests and Rewind Bank with SQL; extend `StatementRoundTripIT`.
- [x] Document the statements in the user guide.
- [x] Run the product discovery review before committing a visible change.
- [x] Run `scripts/local-ci.sh --affected --sonar`; record the acceptance evidence.

## Trace Targets

* req~declare-each-schemas-configuration~1
* dsn~schemas-declared-only-with-sql~1
* dsn~antlr-grammar-for-extension-statements~1

## Planning Audit

Overall: PASS

Sources read: `AGENTS.md`, `PLAN.md`, this changeset, `doc/design/open_issues.md`,
`doc/changesets/0.1.1/025-declare-each-schemas-configuration-and-route-statements-by-it.md`,
`doc/changesets/0.1.1/027-pass-postgresql-statements-through-with-the-clients-own-login.md`, ADR-66, ADR-173, ADR-177,
and ADR-57 in `doc/design/architecture_decisions.md`, `V3__create_gateway_schema_configuration.sql`,
`JdbcSchemaConfigurations`, the scenarios of `statement-forwarder` and `statement-route-resolver`,
`doc/design/domain/statement-intake/use_cases.md`; the reference project's changesets that create and declare
replicable schemas with SQL and its schema declarer use case. Gap review G1 to G9 confirmed (maintainer, 2026-12-09).

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | each criterion has its `@pending` scenario of `schema-declarer` or `schema-lister`, or `StatementRoundTripIT` | |
| trace-targets-exist | REQUIRED | PASS | `req~declare-each-schemas-configuration~1` (written with its scenarios), ADR-173, ADR-66 | |
| dependencies-done | REQUIRED | PASS | GH-25 and GH-27 are merged | |
| open-questions-resolved | REQUIRED | PASS | none open in `doc/design/open_issues.md`; G1 to G9 in `doc/design/resolved_issues.md` | |
| scope-stays-in-bounds | FLAG | PASS | only pass-through declarations; `BUFFERED` and `REPLICABLE` statements stay with their issues (G8) | |
| failure-paths-tested | FLAG | PASS | `42501`, `25001`, `E-SGC-28`, `42710`, `3F000`, and PostgreSQL's own refusal of `CREATE SCHEMA` | |
| scales-without-architecture-change | FLAG | PASS | declarations in the configuration database, read on every transaction by every instance (ADR-52) | |
| events-stay-the-source-of-truth | FLAG | PASS | phase 1: a plain table with its audit, until phase 3 moves it onto the schema-declaration aggregate (ADR-77) | |
| built-as-the-gateways-own-client | FLAG | PASS | phase 1 of the build order: no aggregate yet, by the maintainer's build order of 2026-12-09 | |

## Acceptance Evidence

| Acceptance criterion | Evidence | Status |
|---|---|---|
| The scenarios of `req~declare-each-schemas-configuration~1` pass with the JDBC driver: routing on every instance, `42501`, the created schema, `25001`, `E-SGC-28`, `42710`, the fallback with its audit row, and `SHOW GATEWAY SCHEMAS` | `GatewayCucumberIT`, 32 scenarios with the 8 of `schema-declarer` and the 1 of `schema-lister`, through the protocol connector with the JDBC driver; `dom~schema-declaration-domain-service~1`, 11 scenarios (`SchemaDeclarationDomainServiceDomainAcceptanceTest`); `SchemaDeclarerUseCaseTest` (the race decided again, `E-SGC-31` and `E-SGC-32`); `PostgresqlWireProtocolServerTest`, 25 relay tests (simple and extended protocol, the barrier `Sync`, `E-PG-7`); passed on 2026-12-09 | Verified |
| `psql`, psycopg, and pgx declare, list, and drop a schema through the gateway | `StatementRoundTripIT` (`Slow`), 4 tests: the feature `gateway-schema` of each client answers `CREATE GATEWAY SCHEMA`, lists the row with `PASS_THROUGH`, and answers `DROP GATEWAY SCHEMA`; passed on 2026-12-09 in 51 s | Verified |
| Tests and Rewind Bank declare their pass-through schemas only with SQL; `BUFFERED`, `REPLICABLE`, and the route resolver's Background stay fixture rows | the Background of `statement-forwarder` declares with `CREATE GATEWAY SCHEMA` through the gateway; the Rewind Bank scenario of `statement-route-resolver` declares `accounts`, `transfers`, and `reporting` with SQL; `StatementRoundTripIT` declares with SQL; the exceptions are named in the criterion (maintainer, 2026-12-09) | Verified |
| The demo slice works at its test level | the Rewind Bank scenario of `statement-route-resolver`: the DBA's three `CREATE GATEWAY SCHEMA` statements, then a statement routed to `rewind-bank` with its counter; passed on 2026-12-09 | Verified |

Checks: `scripts/local-ci.sh --affected --sonar` (5 min 17 s; every step but Sonar green), then the recheck: 198
gateway unit tests and the other modules' green, `GatewayApplicationIT` 5, `GatewayCucumberIT` 32, coverage 92.0% of
22 changed classes, Grype no vulnerability, Sonar 0 issues and 0 hotspots, the trace with 0 defects.
