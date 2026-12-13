# GH-56 Return Database Administration to the DBA with Fixtures

**Milestone:** OS-1

## Goal

The gateway creates no user, role, grant, or schema and runs no migration on a client's schema: the DBA provides them,
and every integration test, Cucumber scenario, and end-to-end scenario gets that state from a DBA fixture of its own.

## Design (confirmed with the maintainer, 2026-12-13)

* The user guide's page `doc/user-guide/set-up-the-database.md` lists everything the DBA provides, as fenced `sql`
  blocks after markers `<!-- fresh-database-setup:<part> -->` with placeholders `${NAME}`: the DBA without superuser,
  the gateway's own user, each client's login (password or token), schemas, and grants, and the settings of managed
  PostgreSQL per provider. The `pg_hba.conf` and validator setting stay on the page of token logins, which links to it.
* `FreshDatabaseSetup` (`ddc-test-support`) applies exactly those blocks, as the reference project does. The shared
  container's DBA `ddc_dba` has `CREATEROLE` and the database's grants with grant option, no superuser, and is created
  once per build from the block `dba`; `SharedTestDatabase.applySetup` runs a part as that DBA. Every DBA fixture
  applies its parts with names of its own; its tables and rows are its own migration, run by the same DBA; dropping
  stays with the container's superuser.
* `CREATE GATEWAY SCHEMA` keeps creating a missing schema in the client's own session, with the client's grants, as the
  reference project does (maintainer, 2026-12-13): the gateway uses no right of its own. ADR-59 says so.
* Architecture tests read the SQL in string literals: `DbaProvidesIdentitiesArchitectureTest` (no role, grant, revoke,
  `ALTER SYSTEM`, or `CREATE SCHEMA` in production code, except `CREATE SCHEMA` in the client's session relay),
  `ManagedPostgresqlArchitectureTest` (no `ALTER SYSTEM` in the PostgreSQL plugin), and
  `IntegrationTestIsolationArchitectureTest` (no test writes role or grant SQL itself; tests whose subject that SQL is
  are listed with their reason).
* No planned test of the backlog sets up roles or grants in code; nothing there changes.
* **Security:** the gateway holds no administrative right (`constr~gateway-acts-for-no-one~1`); no new threat.

## Dependencies

* `log-in-with-an-openid-token-through-the-postgresql-protocol`

## Demo Slice (Rewind Bank)

Dana's setup SQL in the user guide is exactly what the demo and the tests run.

## Acceptance Criteria

* No production code creates a role, grant, schema, or migration on a client's schema (an architecture test); a
  schema the client creates through `CREATE GATEWAY SCHEMA` is created in its own session, with its own grants
  (maintainer, 2026-12-13).
* `FreshDatabaseSetup` applies the user guide's database setup as a role without superuser, and the PostgreSQL
  plugin's production code issues no `ALTER SYSTEM` (`constr~managed-postgresql-supported~1`, moved here from
  `pass-postgresql-statements-through-with-the-clients-own-login`, G5, maintainer, 2026-12-09).
* Every current test uses a DBA fixture, and the architecture test fails on one that does not.
* The demo slice's documents or generated artifacts exist and are traced.

## Tasks

- [x] Move every test's setup into DBA fixtures and the user guide's setup SQL.
- [x] Write the architecture tests.
- [x] Write the user guide's database setup SQL and `FreshDatabaseSetup`, which applies exactly those blocks in the
      integration tests (ADR-35).
- [x] Write the user guide's settings for managed PostgreSQL (RDS, Cloud SQL, Azure) beside the database setup, and
      `ManagedPostgresqlArchitectureTest`: no `ALTER SYSTEM` in the plugin's production code.
- [x] Promote `constr~managed-postgresql-supported~1` with ADR-59's evidence.
- [x] Update the planned tests of the backlog: none sets up roles or grants in code.
- [x] Run the product discovery review before committing a visible change.
- [x] Run `scripts/local-ci.sh --affected` and its recheck; record the acceptance evidence. Sonar was not run
      (maintainer, 2026-12-13: no further checks).

## Acceptance Evidence

| Acceptance criterion | Evidence | Status |
|---|---|---|
| No production code creates a role, grant, schema, or migration on a client's schema | `DbaProvidesIdentitiesArchitectureTest`: no role, grant, revoke, `ALTER SYSTEM`, or `CREATE SCHEMA` literal in production code, `CREATE SCHEMA` only in the client's session relay; it detects planted examples; 3 of 3, 2026-12-13 | Verified |
| `FreshDatabaseSetup` applies the guide's setup as a role without superuser; the plugin issues no `ALTER SYSTEM` | `FreshDatabaseSetupTest` (every part of the page fills its placeholders, 3 of 3); `SharedTestDatabase.applySetup` as `ddc_dba` (`CREATEROLE`, no superuser) in every DBA fixture, green in `GatewayCucumberIT` (91 of 91), `PasswordRotationIT`, `StatementRoundTripIT`, `TokenLoginThroughTheGatewayIT`, `ClientSecretLoginThroughTheGatewayIT`, `JavaClientWritesWithItsOwnLoginIT`, `PostgresqlProviderCompatibilityIT`, `PostgresqlOpenidLoginProbeIT`; `ManagedPostgresqlArchitectureTest` 2 of 2 | Verified |
| Every current test uses a DBA fixture, and the architecture test fails on one that does not | `IntegrationTestIsolationArchitectureTest.testsTakeTheirRolesAndGrantsFromTheUserGuidesSetup` and `detectsATestThatGrantsItself`; tests whose subject the SQL is are listed with their reason | Verified |
| The demo slice's documents exist and are traced | `doc/user-guide/set-up-the-database.md`, Dana's setup SQL, is what the tests run; ADR-59 (`dsn~dba-provides-identities~1`) is draft with its `utest` and `itest`; trace clean | Verified |

## Trace Targets

* dsn~dba-provides-identities~1

## Planning Audit

Overall: PASS

Sources read: AGENTS.md, ADR-35, ADR-59, `constr~managed-postgresql-supported~1`, `constr~gateway-acts-for-no-one~1`,
the user guide (README, log in with an OpenID token), `write-integration-and-end-to-end-tests`, the reference project's
fresh database setup and its decision on schema creation in the client's session.

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | every criterion has an architecture test or fixture tagged to `dsn~dba-provides-identities~1` | |
| trace-targets-exist | REQUIRED | PASS | `dsn~dba-provides-identities~1` exists (ADR-59) | |
| dependencies-done | REQUIRED | PASS | `log-in-with-an-openid-token-through-the-postgresql-protocol` is completed | |
| open-questions-resolved | REQUIRED | PASS | `CREATE SCHEMA` in the client's session is kept (maintainer, 2026-12-13) | |
| scope-stays-in-bounds | FLAG | PASS | test setup, user guide, architecture tests; no production behavior changes | |
| failure-paths-tested | FLAG | PASS | a missing part, block, or value is refused; each rule detects a planted violation | |
| scales-without-architecture-change | FLAG | PASS | no runtime change | |
| events-stay-the-source-of-truth | FLAG | PASS | no state added | |
| built-as-the-gateways-own-client | FLAG | PASS | the gateway's own user is set up by the same page as a client's | |
