# GH-35 Define a Pluggable Database Provider SPI

**Milestone:** OS-1

## Goal

Make every database interaction of the gateway, the OpenID login included, a provider that anyone can write and plug in:
PostgreSQL is the first provider, Apache Iceberg the next (OS-2), and nothing outside a provider knows which database it
talks to (`constr~database-neutral-core~1`, maintainer 2026-12-07).

## Design (proposed, to be confirmed with the maintainer)

* `DatabaseProvider` in `ddc-database-spi`, found by `ServiceLoader` and Spring auto-configuration (ADR-56), with:
  * `capabilities()`: which logins it accepts (password, OpenID token, client secret), transactions, prepared
    statements, batches, and a native wire protocol it can serve: only what `serve-the-gateways-database-neutral-protocol-over-websocket`
    and `connect-with-the-jdbc-driver` use; time travel, replication, and `NativeTransactionLogReader` come with the
    issues that use them (N2, ADR-39, maintainer, 2026-12-10);
  * `open(LoginCredentials)`: a session on its database with the client's own login, forwarding an OpenID token where
    the database validates it (PostgreSQL 18 through OAUTHBEARER, `probe-postgresqls-openid-login`), so the database
    authorizes (ADR-145); the provider decides how sessions map onto connections, so that
    `serve-many-sessions-with-few-database-connections` changes no interface (N4);
  * `execute`, `executeBatch`, `prepare`, `fetch` in chunks, `cancel`, `setAutocommit`, `commit`, `rollback`;
  * `metadata()`: catalogs, schemas, tables, columns, types, and keys, in the provider-neutral model of
    `DatabaseMetaData`;
  * a type mapping from the database's types to the neutral column types of the gateway's protocol and to `java.sql`
    types;
  * errors as the database gave them (its SQLSTATE and message), never rewritten.
* The existing ports (`WireProtocolServer`, `LoginForwarder`, `GrantInspector`, `SqlDialect`) become optional parts
  of a provider, offered by its capabilities.
* `ddc-database-postgresql` implements it on PostgreSQL's own JDBC driver and wire protocol.
* `DatabaseProviderCompatibilityKit` in `ddc-test-support` (ADR-98): the contract every provider passes, with a
  provider of its own as the reference fixture; `PostgresqlProviderCompatibilityIT` extends it.
* **Finding the providers (N1, maintainer, 2026-12-10):** the requirement `req~plug-in-database-providers~1` in
  statement intake, which owns the references, with scenarios: readiness lists the providers an instance found; an
  instance refuses to start, with an error code and a mitigation, when a reference's URL names a provider that is not
  installed, when two providers claim one URL scheme, or when a provider's jar fails to load.
* **A provider that fails (N5):** an unchecked exception of a provider ends only its own session, with an error code;
  the other sessions and the connector go on.
* The user guide's page "Write a database provider": the interfaces, the kit, and how to plug a jar into the gateway.
* **Decision:** ADR-151 (`proposed`).
* `LoginCredentials` holds a token as the redacting `AccessToken` of `ddc-identity-spi` and a password in a
  redacting type, never as a plain `String` (ADR-136, P5, maintainer, 2026-12-10).

**As implemented (2026-12-10):**

* **Token logins through a login shim (DB-8, maintainer's choice "JDBC + login shim"):** PostgreSQL's JDBC driver
  42.7.x cannot log in with OAUTHBEARER, so `PostgresqlLoginShim` gives it a socket (`socketFactory`) that is
  `ReferenceConnector`'s TLS connection to PostgreSQL with `verify-full`; while the login runs, the shim answers
  OAUTHBEARER with the client's token and passes the rest on, all on the driver's own thread (ADR-55). A password login
  passes through and the driver runs SCRAM; a cancel goes the same way. `DatabaseLoginTimeoutArchitectureTest` lets the
  connector's nested `ShimSocket` construct a socket, since the driver needs a `Socket` it connects itself.
* `ProviderEndpoint` carries the reference, the verifying TLS, and the login timeout; `JdbcProviderSession` maps any
  JDBC connection onto `ProviderSession`.
* `DatabaseProvider.sharesConnectionsBetweenTransactions()` is how a provider says so (N4); the kit's reference
  provider, `SharingReferenceProvider`, shares one session of a login and is proven on PostgreSQL.
* `GuardedProviderSession` turns a provider's unchecked exception into `E-SPI-2` and ends only that session (N5); the
  gateway opens provider sessions through it from `serve-the-gateways-database-neutral-protocol-over-websocket` on.
* `ReferenceDatabase` keeps its provider, the scheme of its address; `DatabaseProviderCatalog`
  (`dom~database-provider-catalog~1`) decides the start with `E-DDC-47`, `E-DDC-48`, and `E-DDC-49`, and readiness lists
  the providers under `databaseProviders`.
* **Fresh Failsafe summaries (maintainer, 2026-12-10, after the reference project, which hit the same defect):**
  Failsafe adds each run to the summary files it finds, so a summary of an earlier run failed `verify` although the
  tests of the run passed (three times while implementing this issue). The parent POM's
  `drop-earlier-failsafe-summaries` deletes `target/failsafe-reports/failsafe-summary*.xml` at `pre-integration-test`,
  for every group and the Cucumber suites.
* The gateway still reaches the wire protocol, grammar, and dialect through their own `ServiceLoader` entries; a
  provider offers them as optional parts, and the issue that opens provider sessions moves those lookups onto it.

## Dependencies

* `adopt-the-spring-platform-and-the-general-architecture-tests`
* `probe-postgresqls-openid-login`

## Demo Slice (Rewind Bank)

The demo's gateway lists its providers in readiness: `postgresql`.

## Acceptance Criteria

* The PostgreSQL provider passes the compatibility kit, also with a forwarded Keycloak token
  (`PostgresqlProviderCompatibilityIT`, `Keycloak`, `Slow`).
* A test provider in a separate jar is found and used without a change of the gateway.
* The scenarios of `req~plug-in-database-providers~1` pass: readiness lists the providers, and an instance refuses to
  start with an error code for a missing provider, two providers of one URL scheme, and a jar that fails to load.
* The compatibility kit proves that two sessions can share one connection between their transactions where the
  provider says so, and that a provider's unchecked exception ends only its own session, with an error code.
* `DatabaseNeutralityArchitectureTest` also covers the provider SPI's new packages and `ddc-jdbc`: nothing outside a
  provider imports a database's driver, such as `org.postgresql` (N3).
* ADR-151 is `draft` with `Needs` and a test traced to it.
* Every integration-test run starts without an earlier run's Failsafe summaries, so `verify` fails only for the
  tests of the run.
* The demo slice's documents or generated artifacts exist and are traced.

## Tasks

- [x] Specify `req~plug-in-database-providers~1` and its scenarios (`@pending` first).
- [x] Write the SPI, the PostgreSQL provider, and the compatibility kit.
- [x] Write the user guide's page on writing a provider.
- [x] Promote ADR-151 to `draft`.
- [x] Start every integration-test run without the Failsafe summaries of an earlier run.
- [x] Run the product discovery review before committing a visible change.
- [x] Run `scripts/local-ci.sh --affected --sonar`; record the acceptance evidence.

## Trace Targets

* req~plug-in-database-providers~1
* dsn~pluggable-database-providers~1
* dsn~database-plugins-behind-spi~1
* dom~database-provider-catalog~1

## Planning Audit

Overall: PASS

Sources read: `AGENTS.md`, `PLAN.md` (the JDBC driver first, 2026-12-10), this issue,
`doc/changesets/0.1.1/033-serve-the-postgresql-protocol-through-traefik-and-drain-it.md`,
`doc/backlog/012.4-serve-the-gateways-database-neutral-protocol-over-websocket.md`,
`doc/backlog/013.1-connect-with-the-jdbc-driver.md`, `doc/design/architecture_decisions.md` (ADR-39, ADR-56, ADR-136,
ADR-145, ADR-151 to ADR-153, ADR-160), the classes of `ddc-database-spi`, `DatabaseNeutralityArchitectureTest`, and the
reference project's backlog (its database plugins are not implemented yet).

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | the providers in readiness and the three refusals at start are `req~plug-in-database-providers~1` with scenarios; the SPI traces to ADR-151 and ADR-56 (N1, confirmed 2026-12-10) | |
| trace-targets-exist | REQUIRED | PASS | ADR-151 and ADR-56 exist; the requirement is specified first, by the issue's first task | |
| dependencies-done | REQUIRED | PASS | GH-4 and GH-17 are completed changesets | |
| open-questions-resolved | REQUIRED | PASS | N1 to N5 confirmed on 2026-12-10 | |
| scope-stays-in-bounds | FLAG | PASS | only the capabilities the WebSocket protocol and the JDBC driver use (N2) | |
| failure-paths-tested | FLAG | PASS | missing, duplicate, and broken providers refuse the start; a provider's exception ends only its session (N1, N5) | |
| scales-without-architecture-change | FLAG | PASS | the provider maps sessions onto connections, proven by the kit (N4) | |
| events-stay-the-source-of-truth | FLAG | PASS | phase 1 of the build order: no aggregate state | |
| built-as-the-gateways-own-client | FLAG | PASS | phase 1 of the build order | |

Product review: PASS - a Java developer's JDBC driver (013.1) gets a database-neutral session to run statements in,
and an operator sees which providers an instance has; signal: the providers in readiness and the compatibility kit.

## Acceptance Evidence

| Acceptance criterion | Evidence | Result |
|---|---|---|
| The PostgreSQL provider passes the compatibility kit, also with a forwarded Keycloak token | `PostgresqlProviderCompatibilityIT` (`Keycloak`, `Slow`): the kit's 11 tests with Ben's password, with Rewind Bank's app token, and shared, on PostgreSQL 18 with its OpenID validator: 33 run, 0 failed, 2 skipped (sharing, which the PostgreSQL provider does not claim) | Verified |
| A test provider in a separate jar is found and used without a change of the gateway | `InstalledProviders` writes the test provider into a jar of its own, loaded from that jar; `ServiceLoaderDatabaseProvidersTest.findsAProviderInAJarOfItsOwnAndShowsItInReadiness` and the readiness scenario | Verified |
| The scenarios of `req~plug-in-database-providers~1` pass | the 4 scenarios of `database-provider-finder` in `GatewayCucumberIT` and the 4 of `dom~database-provider-catalog~1` in `DomainClassCucumberTest`, none `@pending` | Verified |
| The kit proves shared connections where the provider says so, and that a provider's unchecked exception ends only its own session, with an error code | `sharesOneConnectionBetweenTransactionsWhereItSaysSo` (`SharingSessionsOfOneLogin`), `endsOnlyItsOwnSessionWhenTheProviderFails` (all three), `GuardedProviderSessionTest` | Verified |
| `DatabaseNeutralityArchitectureTest` also covers the provider SPI's new packages and `ddc-jdbc` | `checksTheProviderSpiAndTheJdbcDriver` asserts the imported classes include the SPI, `ddc-jdbc`, and the provider finder, and `onlyThePluginDependsOnPostgresql` checks them | Verified |
| ADR-151 is `draft` with `Needs` and a test traced to it | ADR-151 `Status: draft`, `Needs: impl, utest, itest`; `[impl ->]` on the provider, the finder, and the catalog, `[utest ->]` and `[itest ->]` on their tests | Verified |
| The demo slice's documents or generated artifacts exist and are traced | the demo's gateway lists `postgresql` in readiness: `GatewayApplicationIT.answersReadinessOverCleartextHttp2`; the user guide's page "Write a database provider" | Verified |
| Every integration-test run starts without an earlier run's Failsafe summaries | planted `failsafe-summary-keycloak.xml` and `-cucumber.xml` with 44 errors, then `GatewayApplicationIT`: `drop-earlier-failsafe-summaries` deleted them, 5 tests run, BUILD SUCCESS | Verified |

The scoped pre-merge check: `scripts/local-ci.sh --affected --sonar`: project files, workflows, secrets, JDK 27 build, verify, Grype (no vulnerabilities), and coverage passed; its 4 architecture findings and 13 Sonar issues were fixed in one round, then the guide's recheck: 255 + 270 unit tests and `GatewayApplicationIT` green, unit coverage of the 26 changed classes 92.2% (minimum 90%), Grype clean, Sonar 0 issues and 0 hotspots, maintainability at its baseline; the kit on PostgreSQL rerun after the fixes: 33 run, 0 failed.
