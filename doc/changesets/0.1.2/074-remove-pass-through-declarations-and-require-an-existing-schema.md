# GH-74 Remove Pass-Through Declarations and Require an Existing Schema

**Milestone:** OS-1

## Goal

The DBA owns schemas, roles, and grants, and the gateway is told only what it cannot see: only replicable and
exclusive replicable virtual schemas are declared, and a declaration never creates a schema, it checks the one the
DBA created and registers it (ADR-173, maintainer, 2026-12-14: "schema, roles and permissions must be set by dba" and
"we should only support explicit 'creation' of replicable and exclusive replicable schemas", after the reference
project). This replaces released behavior: `CREATE GATEWAY SCHEMA` declares a pass-through schema and creates a
missing one in the client's own session today.

## Design (confirmed by the maintainer, 2026-12-16)

**Decisions D1 to D7 (maintainer, 2026-12-16, "confirm all"):**

* **D1** The grammar keeps `CREATE GATEWAY SCHEMA` and `DROP GATEWAY SCHEMA` only to refuse them: SQLSTATE `0A000` and
  `E-SGC-118`, whose mitigation says to ask the DBA, inside a transaction or not, changing nothing.
* **D2** The gateway's `createSchema` and the plugin's `ClientSessionAccess.createSchema` go, with the declaration rules
  of the schema declaration domain service; the service keeps the refusal and the listing's rules, and `schema-declarer`
  stays as the use case of the refusal.
* **D3** `req~declare-each-schemas-configuration~1` becomes `~2`; its scenarios are replaced, with new IDs.
* **D4** `SHOW GATEWAY SCHEMAS` keeps its five columns, asks the client's own session which candidates its role may use
  (`has_schema_privilege(..., 'USAGE')`), skips a schema that is gone, and leaves `declared_by` empty unless it is the
  client's role; inside a transaction it is refused with `25001` and `E-SGC-30`.
* **D5** Migration V6 removes the pass-through rows, audited by `migration V6`; routing and listing ignore such rows, and
  every start removes them, audited by `gateway start`, each row once.
* **D6** The mitigation of `E-SGC-20` says "Write to a schema without a replicable declaration until then."
* **D7** The forwarder's and the router's scenarios, the routing audit example, and the Python, Go, and psql round trips
  declare no schema; the DBA fixtures create them.


* `CREATE GATEWAY SCHEMA` and `DROP GATEWAY SCHEMA` are removed from the grammar; a client that sends one gets an
  error code whose mitigation says that a schema needs no declaration. `SHOW GATEWAY SCHEMAS` stays, as a read-only
  view of the replicable declarations and the internal registrations of buffered schemas.
* An undeclared schema passes through to its reference as before; the pass-through rows of `sgc_gateway_schema` are
  removed by a migration (expand and contract: the route already treats an undeclared schema as pass-through). The
  migration deletes only `PASS_THROUGH` rows, keeps the buffered registrations and the replicable declarations, and
  writes one audit row for each removed declaration (`PASS_THROUGH -> -`, by the migration) (G1, maintainer,
  2026-12-16).
* **A rolling upgrade (G3, ADR-52):** while an instance of the older release still accepts `CREATE GATEWAY SCHEMA`,
  a pass-through row can come back after the migration; the new release ignores `PASS_THROUGH` rows when it routes
  and lists, and removes any it finds at start, with its audit row.
* **The listing shows only what the client may see (G2):** `SHOW GATEWAY SCHEMAS` lists only the schemas of the
  session's reference that the client's role may use (`has_schema_privilege(..., 'USAGE')`, asked in the client's own
  session), and names who declared one only to that declarer, so a client does not learn which schemas exist or who
  works on them (the equal refusal of `E-SGC-98`).
* **Where a replicable schema is declared (G4):** after this issue no statement declares one until
  `create-an-exclusive-replicable-virtual-schema` adds its dedicated `CREATE EXCLUSIVE REPLICABLE VIRTUAL SCHEMA`, as
  in the reference project; existing `REPLICABLE` rows stay and are listed; the user guide says so.
* The replicable and exclusive replicable declarations of `create-an-exclusive-replicable-virtual-schema` and its
  slices follow ADR-173: a missing schema gets the same refusal as a missing privilege (`42501`, a mitigation that
  says to ask the DBA), an existing one is checked against its kind before it is registered, and `DROP` removes only
  the registration; PostgreSQL has no materialized or external virtual schema (maintainer, 2026-12-14).
* The scenarios of `declare-each-schemas-configuration` and the schema declaration domain service, the routing
  scenarios that declare `CREATE GATEWAY SCHEMA` in their fixtures, and the user guide follow.
* **Security:** the access document (a client must not learn which schemas exist); no new threat.

## Dependencies

* `declare-each-schemas-configuration-and-route-statements-by-it` (GH-25)
* `buffer-asynchronous-writes-of-a-schema-in-the-gateway` (its internal registration, listed by `SHOW GATEWAY SCHEMAS`)

## Demo Slice (Rewind Bank)

Dana, the DBA, creates the schema `reporting` with its grants; Anna writes to it through the gateway without declaring
it, and her `CREATE GATEWAY SCHEMA reporting` is refused with a mitigation that says no declaration is needed.

## Acceptance Criteria

* `CREATE GATEWAY SCHEMA` and `DROP GATEWAY SCHEMA` are refused with an error code and a mitigation and change
  nothing; a schema nobody declared passes through, and existing pass-through declarations are removed by the
  migration without changing a route.
* `SHOW GATEWAY SCHEMAS` lists the replicable declarations and the buffered registrations of the session's reference
  that the client's role may use, and no other user's name.
* The migration removes only the pass-through declarations, each with an audit row; a pass-through row written by an
  older instance during a rolling upgrade changes no route, is not listed, and is removed at the next start with its
  audit row.
* The user guide says that a replicable schema is declared with the statement of
  `create-an-exclusive-replicable-virtual-schema`, and that existing replicable declarations stay.
* The scenarios, the user guide, and the fixtures no longer declare pass-through schemas; ADR-173 has its tests.

## Tasks

- [x] Rewrite the scenarios of the schema declarer and the domain service; remove the statements from the grammar.
- [x] Write the migration that removes the pass-through declarations.
- [x] Update the user guide and the Rewind Bank fixtures, which create their schemas as the DBA.
- [x] Run the product discovery review before committing a visible change.
- [ ] Run `scripts/local-ci.sh --affected`, and Sonar in the final pre-merge check; record the acceptance evidence.

## Trace Targets

* dsn~schemas-declared-only-with-sql~1

## Acceptance Evidence

| Acceptance criterion | Evidence | Status |
|---|---|---|
| `CREATE GATEWAY SCHEMA` and `DROP GATEWAY SCHEMA` are refused with an error code and a mitigation and change nothing; a schema nobody declared passes through; the migration removes pass-through declarations without changing a route | `scn~statement-intake.schema-declarer-refuses-a-removed-declaration-statement~1` (3 examples), `-refuses-a-removed-declaration-statement-inside-a-transaction~1`, `-passes-a-schema-the-dba-created-through-without-a-declaration~1`; `scn~domain-schema-declaration-domain-service_refuses-a-removed-declaration-statement~1`; `SchemaDeclarerUseCaseTest`, `AntlrGatewayStatementParserTest`, `ProtocolGatewayStatementsTest`; `JdbcSchemaConfigurationsIT` with V6; GatewayCucumberIT 141 of 141, 2026-12-16 | Verified |
| `SHOW GATEWAY SCHEMAS` lists the replicable declarations and buffered registrations of the session's reference that the client's role may use, and no other user's name | `scn~statement-intake.schema-lister-lists-what-the-client-may-use~1` on PostgreSQL (owned, `USAGE`, no privilege, dropped, other reference); `scn~domain-schema-declaration-domain-service_lists-the-sessions-reference-and-what-its-role-may-use~1`, `-names-the-declarer-only-to-itself~1`, `-refuses-a-listing-inside-a-transaction~1`; `PostgresqlWireProtocolServerTest.asksTheClientsOwnSessionWhichSchemasItsRoleMayUse`, 2026-12-16 | Verified |
| The migration removes only pass-through declarations, each with an audit row; an older instance's pass-through row changes no route, is not listed, and is removed at the next start with its audit row | `V6__remove_pass_through_declarations.sql` (deletes `mode = 'PASS_THROUGH'` only, audited by `migration V6`); `scn~statement-intake.schema-lister-leaves-out-a-pass-through-row-of-an-older-release~1` (not listed, default route, removed by `gateway start` with its audit row); `JdbcSchemaConfigurationsTest`, `PassThroughDeclarationsRemovalTest`, 2026-12-16 | Verified |
| The user guide says that a replicable schema is declared with the statement of `create-an-exclusive-replicable-virtual-schema`, and that existing replicable declarations stay | `doc/user-guide/README.md`, "Schemas need no declaration" | Verified |
| The scenarios, the user guide, and the fixtures no longer declare pass-through schemas; ADR-173 has its tests | the forwarder's, the router's, and the declarer's scenarios and glue, `set-up-the-database.md`, the Python, Go, and psql round trips; `DbaProvidesIdentitiesArchitectureTest.createsNoSchema`; ADR-173's `impl` and `utest` tags, trace without defects in 2112 items, 2026-12-16 | Verified |

## Planning Audit

Overall: PASS

Sources read: `AGENTS.md`, `PLAN.md`, this changeset, GH-70's changeset, ADR-52, ADR-173, ADR-149, the
grammar `GatewayStatements.g4`, `ProtocolGatewayStatements`, `JdbcSchemaConfigurations`, migration V3, the security
assessment (A01, data at rest), and the reference project's changesets of the same step (a dedicated statement declares
a replicable schema; the generic declarations are removed, and a release that still names one is refused with the
replacement).

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | each criterion becomes scenarios of the schema declarer and lister, or ADR-173's tests | |
| trace-targets-exist | REQUIRED | PASS | `dsn~schemas-declared-only-with-sql~1` (ADR-173, draft) exists | |
| dependencies-done | REQUIRED | PASS | GH-25 merged; `buffer-asynchronous-writes-of-a-schema-in-the-gateway` completed (GH-70) | |
| open-questions-resolved | REQUIRED | PASS | G1 to G5 confirmed by the maintainer, 2026-12-16 ("confirm all") | |
| scope-stays-in-bounds | FLAG | PASS | the replicable statement stays with `create-an-exclusive-replicable-virtual-schema` (G4); ending a buffered registration is `end-a-buffered-registration-when-its-schema-is-gone` (G5) | |
| failure-paths-tested | FLAG | PASS | a rolling upgrade, where an older instance still accepts `CREATE GATEWAY SCHEMA`, is an acceptance criterion (G3) | |
| scales-without-architecture-change | FLAG | PASS | the registrations are read per instance from the configuration database (ADR-52) | |
| events-stay-the-source-of-truth | FLAG | PASS | phase 1: plain tables; the migration keeps the audit (G1) | G1 |
| built-as-the-gateways-own-client | FLAG | PASS | phase 1: no aggregate state is added | |

Gaps, confirmed by the maintainer on 2026-12-16 and applied above:

* **G1 The migration keeps the buffered registrations and audits what it removes.** Scenario: a schema registered at its
  first asynchronous write (`BUFFERED`) and one declared pass-through; the migration runs. Consequence without it: a
  delete by mode alone is right, but the audit loses the end of each removed declaration. Proposal: the migration
  deletes only `PASS_THROUGH` rows and writes one audit row each (`PASS_THROUGH -> -`, by the migration); an
  acceptance criterion says so.
* **G2 `SHOW GATEWAY SCHEMAS` reveals schemas and their declarers to every client.** Scenario: a client of reference
  `bank` runs it and sees every reference's buffered and replicable schemas with the user who declared them.
  Consequence: it undoes the equal refusal of `E-SGC-98` (a client must not learn which schemas exist) and shows
  other users' names. Proposal: list only the session's reference and only schemas the client's role may use
  (`has_schema_privilege(..., 'USAGE')` in the client's own session), without `declared_by` for others; a scenario.
* **G3 A rolling upgrade with several instances.** Scenario: instance 1 runs the new release and its migration;
  instance 2 still runs the old one and accepts `CREATE GATEWAY SCHEMA accounts`. Consequence: a pass-through row
  returns after the migration. Proposal: the new release ignores `PASS_THROUGH` rows when it routes and lists, and
  removes any it finds at start, with its audit row; a scenario.
* **G4 Say where a replicable schema is declared from now on.** Scenario: an operator reads the user guide after this
  issue and wants a replicable schema. Consequence: no statement declares one until
  `create-an-exclusive-replicable-virtual-schema`. Proposal: the design and the user guide say that its dedicated
  `CREATE EXCLUSIVE REPLICABLE VIRTUAL SCHEMA` comes with that issue, as in the reference project; existing
  `REPLICABLE` rows stay and are listed.
* **G5 (later) Ending a buffered registration.** Scenario: the DBA drops a buffered schema. Consequence: its
  registration and its listing stay. Applied: `end-a-buffered-registration-when-its-schema-is-gone` (014.7.6).

Product review: SUGGEST, applied - outcome: Dana creates schemas as the DBA and Anna writes without a declaration; signal: the
refusal's mitigation and `SHOW GATEWAY SCHEMAS`. G2 is the finding a person would notice first: a listing that shows
other teams' schemas and names.
