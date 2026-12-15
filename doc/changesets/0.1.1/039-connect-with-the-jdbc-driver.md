# GH-39 Connect with the JDBC Driver

**Milestone:** OS-1

## Goal

Give Java applications and JDBC tools the gateway's own JDBC driver, as the reference setup gives its database's
clients a driver of its gateway (maintainer, 2026-12-07: high priority): a thin driver over the gateway's database-neutral
protocol that logs in with Keycloak and works the same for every database provider, PostgreSQL first, Iceberg next.

## Design (proposed, to be confirmed with the maintainer)

* **The main client of OS-1:** `sgc-jdbc` is the Java client that OS-1 supports first (maintainer, 2026-12-07); the
  OS-1 story's `bank-backoffice` uses it (`EndToEndScenariosIT#theFirstEventReachesEveryDatabase`).
* **A thin driver:** `sgc-jdbc` implements `java.sql` over the WebSocket protocol of
  `serve-the-gateways-database-neutral-protocol-over-websocket`; types, metadata, warnings, and errors are the
  provider's, as the protocol carries them; no logic of its own beyond the protocol (ADR-153, superseding ADR-107).
* **URL:** `jdbc:sgc://host1,host2:443/<database>?provider=postgresql`; failover between hosts and a reconnect after
  a dropped connection come with `log-in-with-sgc-jdbc-through-traefik-and-keycloak-and-reconnect`. The PostgreSQL provider accepts the options of
  PostgreSQL's JDBC driver that mean something through the gateway (`currentSchema`, `ApplicationName`, `readOnly`,
  `defaultRowFetchSize`, `options`), with their meaning unchanged.
* **No drop-in driver (maintainer, 2026-12-11):** an application that wants only PostgreSQL's behaviour keeps
  PostgreSQL's own driver and points its URL at the gateway, which speaks PostgreSQL's wire protocol
  (`pass-statements-through-unchanged`); `sgc-jdbc` registers only `jdbc:sgc:` and has no class or URL prefix of
  PostgreSQL's driver, so both drivers can sit on one class path without competing for a URL.
* **Keycloak login:** the client ID and secret as user and password (exchanged at Keycloak by the gateway), or a token
  supplier (`sgc.tokenSupplier`), or a token property; no secret is logged (ADR-136). Renewing a token, logging in
  through Traefik, and reconnecting are `log-in-with-sgc-jdbc-through-traefik-and-keycloak-and-reconnect`; DBeaver and
  CloudBeaver are `use-dbeaver-and-cloudbeaver-with-sgc-jdbc` (sliced on 2026-12-10, as the reference project sliced
  its driver, so that the driver and its benchmark come first).
* **A small client footprint (after the reference project):** `sgc-jdbc` is built for Java 17, so that applications
  on older Java versions can use it, and depends only on the JDK's WebSocket client and Jackson; an ArchUnit test
  refuses any other dependency of its classes.
* **Metadata values from the database's own driver (after the reference project):** the plain values of
  `DatabaseMetaData` (product name and version, quote string, keywords, the `supports…` answers) are recorded from
  PostgreSQL's driver by a probe (`Benchmark`) into `postgresql-database-metadata.properties`, which the PostgreSQL
  provider serves; schemas, tables, columns, keys, and types come from the provider's `metadata()`.
* **Every `java.sql` method decided:** a unit test checks by reflection that every abstract method of the `java.sql`
  interfaces the driver implements is implemented or declared unsupported (`SQLFeatureNotSupportedException`), so a
  new Java version cannot leave a method silently undecided.
* **Differences recorded:** every difference the conformance corpus finds that is not fixed is a `DB-` entry in
  `doc/design/postgresql_database_issues.md` (`document-database-issue`); a prepared statement keeps its parameters after a run,
  as PostgreSQL's driver does.
* **Zero difference:** a conformance corpus runs through PostgreSQL's own driver directly on PostgreSQL and through this
  driver on the gateway, and the build fails on any difference in rows, types, update counts, warnings, or SQLSTATEs.
* `SgcConnection.send(message)` for event-sourcing messages comes with
  `publish-domain-schemas-and-translate-event-sourcing-messages`.
* **Unit tests without containers (J2, after the reference project):** the driver's logic is tested against a scripted
  transport and the TLS WebSocket test server of GH-37 (`OwnWebSocketInstance`, `NeutralProtocolClient`), so the
  coverage gate of the changed classes passes without the `Slow` tests.
* **Read while sending (J4, ADR-186, ADR-187):** the driver reads answers while it sends, because the gateway stops
  reading a session's messages while 1024 messages or `sgc.gateway.ws.max-waiting-size` bytes wait; `Statement.cancel`
  comes from another thread; an open `ResultSet` in autocommit is read into memory when the next statement starts, as
  PostgreSQL's driver keeps the whole result in autocommit.
* **One jar for a tool (C1, maintainer, 2026-12-11):** besides its plain jar, `sgc-jdbc` ships a self-contained jar
  with Jackson relocated inside, so that CloudBeaver and DBeaver load the driver from one uploaded file; demos 1 to 4
  show their results in CloudBeaver.
* **Metadata that keeps a tool's navigator working (C2, maintainer, 2026-12-11):** the `DatabaseMetaData` calls
  CloudBeaver makes (catalogs, schemas, tables, columns, primary keys, indexes, foreign keys, procedures, functions,
  and type info) return result sets, empty where the gateway has nothing, instead of throwing.
* **One token login:** a token login and a client-secret login reuse the token login admitter of
  `log-in-with-an-openid-token-through-the-postgresql-protocol`, with its refusals and session end (`E-SGC-34`, `E-SGC-35`,
  `E-SGC-36`), instead of a second implementation (P3, maintainer, 2026-12-10).

## Dependencies

* `serve-the-gateways-database-neutral-protocol-over-websocket`
* `share-a-real-keycloak-and-vault-in-the-test-environment`

## Demo Slice (Rewind Bank)

`bank-app` connects with `sgc-jdbc` and `jdbc:sgc://gateway/bank`, and logs in with its client ID and secret.

## Acceptance Criteria

* `JavaClientWritesWithItsOwnLoginIT` (`Keycloak`, `Slow`), against the real Keycloak, PostgreSQL 18, and a running
  gateway, proves the path end to end, as the reference setup proves its Python client over WebSocket
  (maintainer, 2026-12-07): the Java client logs in over WebSocket with a Keycloak token, runs an `INSERT`, and receives
  its update count and a `SELECT`'s rows; a query directly on PostgreSQL shows the row written under the client's own
  role, so PostgreSQL authenticated the token and its grants decided; a client whose role lacks the grant is refused by
  PostgreSQL with its SQLSTATE, not by the gateway.
* The scenarios of `req~connect-with-the-jdbc-driver~1` pass in `GatewayCucumberIT` on the shared PostgreSQL with the
  stand-in realm: each login kind, prepared statements, batches, large results, cancel, transactions, and
  `DatabaseMetaData`; `JavaClientWritesWithItsOwnLoginIT` proves the token and client-secret logins against the real
  Keycloak (maintainer, 2026-12-11).
* `sgc-jdbc` runs on Java 17 and its classes depend on nothing but the JDK and Jackson (ArchUnit); every abstract
  `java.sql` method is implemented or declared unsupported (unit test); the DBA fixtures still get PostgreSQL's own
  driver with `sgc-jdbc` on the same class path.
* The conformance corpus shows no difference between PostgreSQL's driver on PostgreSQL and this driver on the gateway.
* The database session names the client's application: `pg_stat_activity.application_name` shows the driver's
  `ApplicationName` through the gateway, as with PostgreSQL's own driver (J1, after the reference project).
* The conformance corpus runs a second statement while a result is open in autocommit, with no difference (J4).
* The recheck passes a feature filter to `GatewayCucumberIT` only, so the other Cucumber suites keep their own features
  (J3, after the reference project).
* The self-contained jar holds Jackson relocated and loads alone in a fresh class loader; the `DatabaseMetaData`
  calls CloudBeaver makes return result sets (unit test with the pinned list) (C1, C2).
* ADR-153 is `draft` with `Needs` and a test traced to it; ADR-107 is superseded.
* The demo slice's documents or generated artifacts exist and are traced.

## Tasks

- [x] Specify the requirement and its scenarios (`@pending` first).
- [x] Write `sgc-jdbc`.
- [x] Record PostgreSQL's driver's metadata values with a probe.
- [x] Write the conformance corpus and its comparison.
- [x] Document the driver in the user guide, and when to keep PostgreSQL's own driver instead.
- [x] Promote ADR-153 to `draft`; mark ADR-107 superseded.
- [x] Write `JavaClientWritesWithItsOwnLoginIT`.
- [x] Write the driver's unit tests against a scripted transport and the TLS WebSocket test server (J2).
- [x] Build the self-contained jar, and answer the metadata calls CloudBeaver makes (C1, C2).
- [x] Pass the recheck's feature filter to `GatewayCucumberIT` only (J3).
- [x] Bound an idle implicit cursor, and document the DBA's timeouts for it (ADR-187).
- [x] Run the product discovery review before committing a visible change.
- [x] Run `scripts/local-ci.sh --affected`, and Sonar in the final pre-merge check; record the acceptance evidence.

## Trace Targets

* req~connect-with-the-jdbc-driver~1
* dsn~jdbc-driver-over-the-gateway-protocol~1

## Planning Audit

Overall: PASS

Sources read: `AGENTS.md`, `PLAN.md`, `doc/developer_guide.md` ("Workflow handoff", "Which checks to run when"),
this changeset, `doc/changesets/0.1.1/037-serve-the-gateways-database-neutral-protocol-over-websocket.md`,
`doc/changesets/0.1.1/013-share-a-real-keycloak-and-vault-in-the-test-environment.md`, `doc/api/websocket-protocol-v1.md`,
ADR-107, ADR-136, ADR-152, ADR-153, ADR-185 to ADR-187, `req~connect-with-the-jdbc-driver~1`, the reference project's
completed drop-in JDBC driver (2026-12-10).

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | every criterion names its test or check and serves `req~connect-with-the-jdbc-driver~1` or ADR-153 | |
| trace-targets-exist | REQUIRED | PASS | `req~connect-with-the-jdbc-driver~1` and `dsn~jdbc-driver-over-the-gateway-protocol~1` exist | |
| dependencies-done | REQUIRED | PASS | GH-37 and GH-13 are completed | |
| open-questions-resolved | REQUIRED | PASS | the gap review of 2026-12-10 (J1 to J4) is confirmed (maintainer: "confirm all") | |
| scope-stays-in-bounds | FLAG | PASS | renewal, reconnect, Traefik, and DBeaver stay in 013.1.2 and 013.1.3 | |
| failure-paths-tested | FLAG | PASS | refused logins, refused grants, cancel, and the conformance corpus's errors | |
| scales-without-architecture-change | FLAG | PASS | the driver holds no state of the gateway; sessions share the instance limit (GH-37) | |
| events-stay-the-source-of-truth | FLAG | PASS | no stored state | |
| built-as-the-gateways-own-client | FLAG | PASS | phase 1 (build order): the configuration stays in plain SQL tables | |

## Acceptance Evidence

| Acceptance criterion | Evidence | Status |
|---|---|---|
| `JavaClientWritesWithItsOwnLoginIT` proves the path end to end against the real Keycloak and PostgreSQL 18 | `JavaClientWritesWithItsOwnLoginIT` (`Keycloak`, `Slow`): 2 tests, 0 failures, 2026-12-11; a Keycloak token writes a row and reads it back, and the DBA's direct query shows `written_by = bank_app`; `payments_feed` logs in with its client secret as itself, and PostgreSQL refuses its insert with `42501` (`permission denied for schema bank_app`), with no row written | Verified |
| The scenarios of `req~connect-with-the-jdbc-driver~1` pass in `GatewayCucumberIT` with the stand-in realm | `GatewayCucumberIT` with the feature: 9 scenarios, 0 failures, 2026-12-11 (tool and metadata, token, client secret, conformance corpus, options, cancel, refused grant, idle result released, large idle result closed); failover stays `@pending` for OS-2; `[at ->]` tags in `JdbcDriverUseCaseAcceptanceTest`; the trace passes | Verified |
| `sgc-jdbc` runs on Java 17, depends only on the JDK and Jackson, implements or refuses every abstract `java.sql` method; the DBA fixtures still get PostgreSQL's own driver | `JavaVersionTest` (class major version at most 61); `DatabaseNeutralityArchitectureTest.theJdbcDriverDependsOnlyOnTheJdkJacksonAndTheErrorCodes`; `JavaSqlCompletenessTest`; `JdbcDriverDatabase` and the corpus open `jdbc:postgresql:` connections through `DriverManager` with `sgc-jdbc` on the same class path | Verified |
| The conformance corpus shows no difference between PostgreSQL's driver and this driver on the gateway | scenario `scn~statement-intake.jdbc-driver-gives-the-same-answers-as-postgresqls-driver~1`: 79 transcript lines equal; the corpus first found four differences, of which three were fixed in the driver (`java.sql.Array`, timestamp text, `bytea` text); a vendor type (`Types.OTHER`, such as `jsonb`) is compared by its type, type name, and text, because its `PGobject` class belongs to PostgreSQL's driver (documented in the user guide) | Verified |
| `pg_stat_activity.application_name` shows the driver's `ApplicationName` (J1) | scenario `scn~statement-intake.jdbc-driver-keeps-the-options-of-postgresqls-driver~1`; `JdbcProviderSessionTest.namesTheApplicationInTheDatabaseSession`; `NeutralProtocolSessionServerUseCaseTest.namesTheClientsApplicationInTheDatabaseSessionOrClosesItWhenRefused` | Verified |
| The corpus runs a second statement while a result is open in autocommit, with no difference (J4) | `ConformanceCorpus.secondStatementWhileAResultIsOpen`, part of the equal transcripts above | Verified |
| The recheck passes a feature filter to `GatewayCucumberIT` only (J3) | `scripts/affected-tests.py` (`CUCUMBER_FEATURES`), `scripts/local-ci.sh` (`-Dcucumber.it.features`), the gateway's profile `selected-cucumber-features`; a run with two selected features: `GatewayCucumberIT` 24 scenarios, `DomainClassCucumberTest` its own 45 | Verified |
| The self-contained jar holds Jackson relocated and loads alone; the `DatabaseMetaData` calls CloudBeaver makes return result sets (C1, C2) | `SelfContainedJarIT`: every class of `sgc-jdbc-<version>-all.jar` lies in the driver's package, the jar registers only `SgcDriver` in a class loader that sees only the JDK, and its mapper is the relocated Jackson; `SgcDatabaseMetaDataTest` with the pinned list of CloudBeaver's calls | Verified |
| ADR-153 is `draft` with `Needs` and a test traced to it; ADR-107 is superseded | ADR-153 `draft`, `Needs: impl, utest, itest`; `[itest ->]` in `JavaClientWritesWithItsOwnLoginIT` and `SelfContainedJarIT`; ADR-107 superseded by ADR-153; the trace passes | Verified |
| The demo slice's documents or generated artifacts exist and are traced | `bank-app` connects with `jdbc:sgc:` and its client ID and secret: scenario `scn~statement-intake.jdbc-driver-logs-in-with-its-client-id-and-secret~1` and `JavaClientWritesWithItsOwnLoginIT`; the Rewind Bank documents name `jdbc:sgc://gw-1:8765/bank`; the user guide's page `connect-with-the-jdbc-driver.md` | Verified |

Checks: `scripts/local-ci.sh --affected` passed on 2026-12-11 (integration tests: all, because scripts and POMs changed; verify 226 s), then the recheck of its warning fixes: unit coverage of the 40 changed classes 93.3% (gate 90%), Grype without findings. Sonar, final pre-merge check: 87 issues of the pull request fixed, S2143, S1133, and S4144 accepted for the driver's `java.sql` classes (maintainer, 2026-12-11).
