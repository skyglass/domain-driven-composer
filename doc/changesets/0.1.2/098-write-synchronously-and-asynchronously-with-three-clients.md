# GH-98 Write Synchronously and Asynchronously with Three Clients

**Milestone:** OS-1

## Goal

Prove with a Java, a Python, and a Go client that a buffered schema answers a synchronous write with the database's own
answer and an asynchronous write once its batch is durable in object storage, and document how each client chooses.

## Design (proposed, to be confirmed with the maintainer)

* **The documented way:** the user-guide page "Write synchronously or asynchronously", one tab per client (the
  PostgreSQL JDBC driver, psycopg, pgx), each with a runnable example: connect through Traefik with host, port, client ID,
  and client secret; mark a transaction's first write `/* sgc: async */` or `/* sgc: sync */`, or use the session
  setting; what the client sees back (the notice with the transaction ID, the row counts) and that a read after an
  asynchronous commit waits for its apply.
* **The examples are the tests:** each tab's example runs in the end-to-end environment with Rewind Bank's data.
* **Java is the main client** for every scenario, error paths included; Python and Go run the happy paths
  synchronously and asynchronously, once and thoroughly.
* **A probe first:** which of the three drivers keeps a leading comment; a tab whose driver strips it uses the session
  setting, and says so.
* **Migrating from the reference setup's database (maintainer, 2026-12-10):** the user-guide section "Migrate from
  the reference setup's database to the gateway" has one tab per client of that database: the adapted JDBC client
  (`sgc-jdbc`, ADR-153), psycopg, and pgx, the last two on the PostgreSQL protocol through Traefik; Python and Go drivers on
  the gateway's WebSocket protocol (ADR-152) follow in `connect-python-and-go-clients-over-the-gateways-websocket-protocol`
  (G1, merge review of GH-96, maintainer, 2026-12-18: "confirm all"). Each tab shows the client's configuration for that database before and its gateway configuration after,
  side by side: the host and port (Traefik's), the
  certificate the client trusts (the gateway's own, ADR-161), the login (the client's own database login, or a
  Keycloak client ID and secret or token; the gateway has no password of its own), and the settings that do not carry
  over, each with what replaces it. Every tab's "after" example runs as a test, like the other examples of the page.
  No other project or product is named, here or in the guide (maintainer, 2026-12-12).
* **The first write (A4, handoff of the reference project, maintainer, 2026-12-16):** measure each writer's first
  write after a start (0.3 to 0.9 s in GH-70, longer the more the log held) and the first write into a new bucket (about
  8 s on SeaweedFS in the reference project, longer than a 5 s request timeout); check the object storage's request
  timeout against it, and document the slow first write in the user guide instead of warming the bucket.
* **The same asynchronous writes over WebSocket (C5, (handoff of a client library of the gateway, maintainer, 2026-12-17: "confirm all")):** `/* sgc: async */` and `/* sgc: sync */` markers,
  `W-SGC-96` (on the statement in autocommit, on the connection at commit), and untyped parameters work through
  `sgc-jdbc`'s WebSocket protocol as through the PostgreSQL protocol, decided by the same use case.
* **Clients test against a pinned gateway (C6, (handoff of a client library of the gateway, maintainer, 2026-12-17: "confirm all")):** each demo client names one gateway commit in one file,
  and its tests install exactly that commit, checking its version; a change of the pin is reviewed. The test-support
  module offers a JUnit extension that starts the gateway jar in a JVM of its own beside the shared PostgreSQL, gives
  each test class its own schema and role, and is shared between JUnit classes and Cucumber suites by a lease counter.

* **Grants of the clients' roles (P1, merge review of GH-82, maintainer, 2026-12-17: "confirm all"):** each client's role holds the privileges its asynchronous
  writes need, granted by the user guide's setup parts; otherwise intake refuses them with `E-SGC-122` (ADR-146).

* **Producers and deadlines through every client (G2, merge review of GH-96, maintainer, 2026-12-18: "confirm all"):**
  the probe records for each driver whether the leading comment, with `producer`, `epoch`, `seq`, and `deadline`,
  reaches the gateway; a driver that strips it gets a backlog issue for `SET LOCAL` settings of the producer and the
  deadline. The Java tab shows a producer that resends after a lost answer.
* **Clients in containers (G3, same review):** each Python and Go client runs in a test container of the official
  python or golang image, tagged `Slow`, so the build and the CI workflows need no Python or Go of their own.
* **Each example shows its outcome (G4, same review):** each tab ends with `SHOW GATEWAY OUTCOME '<key>'`, which shows
  the asynchronous write applied.

## Dependencies

* `buffer-asynchronous-writes-of-a-schema-in-the-gateway`
* `read-your-asynchronous-writes-in-the-same-session` (a read after an asynchronous commit waits for its apply)
* `connect-with-the-jdbc-driver`

## Demo Slice (Rewind Bank)

`payments-feed` in Java, a Python reconciliation script, and a Go settlement tool each write synchronously and
asynchronously into `card_feed`.

## Acceptance Criteria

* The scenarios of `req~choose-synchronous-or-asynchronous-writes-in-every-client~1` pass with all three clients
  (`Slow`), and every example of the user-guide page is run by a test.
* The section "Migrate from the reference setup's database to the gateway" of the user guide has a tab for the
  adapted JDBC client, the Python driver, and the Go driver, each with the configuration before and the gateway
  configuration after, and a test runs
  every "after" example against the gateway (`Slow`); the Python and Go tabs use psycopg and pgx (G1).
* The probe records per driver whether the marker's producer and deadline reach the gateway, and a driver that strips
  them has a backlog issue for session settings (G2); the Java tab shows a producer's resend after a lost answer.
* The Python and Go clients run in test containers; no CI workflow changes (G3).
* Each tab ends with `SHOW GATEWAY OUTCOME '<key>'` showing the write applied (G4).
* The probe's result per driver is recorded in `doc/design/postgresql_database_issues.md` when a driver strips comments.
* The first asynchronous write of each client after a gateway start is measured, and its wait of 0.3 to 0.9 s
  (`doc/experiments/buffered-asynchronous-writes.md`) is explained and, when the gateway causes it, removed
  (plan review of GH-70, maintainer, 2026-12-16).
* The demo slice's documents or generated artifacts exist and are traced.
* A pooled `sgc-jdbc` connection that committed a synchronous transaction still writes asynchronously: its next
  asynchronous transaction is answered with `W-SGC-96` and applied (moved from
  `keep-an-asynchronous-transaction-after-a-committed-synchronous-one`, maintainer, 2026-12-18: "confirm").

## Tasks

- [x] Specify the requirement and its scenarios (`@pending` first): `req~choose-synchronous-or-asynchronous-writes-in-every-client~1`
      with five scenarios of the use case `write-mode-dispatcher`, tagged `Slow`.
- [x] Probe the three drivers' handling of a leading comment: JDBC, psycopg, and pgx all keep it, so no session
      setting is needed (red run of the five scenarios, 2026-12-18).
- [x] Decide the statements of a WebSocket session as on PostgreSQL's wire protocol (C5): the WebSocket connector
      takes each session's decisions from the same `ProtocolSession`, the answers carry a `warnings` field, `sgc-jdbc`
      returns them from `getWarnings()`, a changed role is refused for asynchronous writes, and the security
      assessment says so.
- [x] Write the user-guide page and its three tabs, with the examples as tests: `write-synchronously-or-asynchronously.md`,
      run by the scenario `runs-the-user-guides-example-of-every-client` and kept equal by `WriteModesGuidePageTest`;
      the values are in the statements until `take-binary-parameters-in-asynchronous-writes` (maintainer,
      2026-12-18: "confirm a").
- [x] Write the user-guide section "Migrate from the reference setup's database to the gateway", with a before-and-after
      tab for the adapted JDBC client, the Python driver, and the Go driver, and a test per "after" example: each
      "after" is part of an example the scenarios run (`WriteModesGuidePageTest`); the examples log in with
      `channel_binding=disable`, as a password login with the gateway's own certificate needs.
- [x] Show the Java producer that resends after a lost answer (G2): `ProducerResendExample` on the user-guide page, run
      by the scenario `runs-the-user-guides-producer-example`.
- [x] Measure and remove the slow first write after a start: a new log numbered its objects from 1 in the group's term
      and tried every taken key first; it now numbers them from its start time (`BufferedWritesBenchmarkIT`, max
      18 to 24 ms instead of 0.3 to 0.9 s, `doc/experiments/buffered-asynchronous-writes.md`).
- [x] Run the product discovery review before committing a visible change.
- [x] Run `scripts/local-ci.sh --affected`, and Sonar in the final pre-merge check; record the acceptance evidence
      (scoped check green in 12.8 min, coverage of the changed classes 95.1%; Sonar: no finding in this pull request's
      code).

## Trace Targets

* req~choose-synchronous-or-asynchronous-writes-in-every-client~1

## Planning Audit

Overall: PASS

Sources read: `AGENTS.md`, this changeset, the user guide ("Producers and deadlines", the session settings), the
backlog, the changeset of GH-96, `scripts/workflow-state.py`.

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | G1 to G4 confirmed (maintainer, 2026-12-18: "confirm all"); each criterion names its evidence | |
| trace-targets-exist | REQUIRED | PASS | `req~choose-synchronous-or-asynchronous-writes-in-every-client~1` is specified, proposed | |
| dependencies-done | REQUIRED | PASS | GH-39, GH-70, GH-80 are completed | |
| open-questions-resolved | REQUIRED | PASS | G1 to G4 confirmed | |
| scope-stays-in-bounds | FLAG | PASS | the WebSocket drivers for Python and Go moved to their own issue (G1) | |
| failure-paths-tested | FLAG | PASS | Java runs every error path; Python and Go the happy paths | |
| scales-without-architecture-change | FLAG | PASS | the WebSocket session takes the same per-session decisions as the PostgreSQL protocol (C5); no shared state of its own | |
| events-stay-the-source-of-truth | FLAG | PASS | no state of its own | |
| built-as-the-gateways-own-client | FLAG | PASS | the examples are clients of the gateway | |

## Acceptance Evidence

| Acceptance criterion | Evidence | Status |
|---|---|---|
| The scenarios pass with all three clients, every guide example run by a test | `write-mode-dispatcher/scenarios.feature` in `GatewayCucumberIT` (15 of 15, Java, Python, Go), `[at -> scn~write-intake.write-mode-dispatcher-runs-the-user-guides-example-of-every-client~1]`; `WriteModesGuidePageTest` | Verified |
| The migration section with before and after per client, each "after" run against the gateway | `write-synchronously-or-asynchronously.md`; `WriteModesGuidePageTest.migratesToConfigurationsThatTheScenariosRun`; the "after" code is part of `SgcJdbcPoolExample`, `write_modes.py`, and `write_modes.go`, which the scenarios run | Verified |
| The probe per driver (G2), and the Java producer's resend | the probe: JDBC, psycopg, and pgx keep the marker's comment (Tasks); `scn~write-intake.write-mode-dispatcher-runs-the-user-guides-producer-example~1` with `ProducerResendExample` | Verified |
| The Python and Go clients in test containers; no CI workflow change (G3) | `ClientContainers`; `git diff origin/main -- .github` is empty | Verified |
| Each tab ends with `SHOW GATEWAY OUTCOME` (G4) | the three examples print `outcome: applied`, asserted by the guide scenario | Verified |
| A driver that strips comments is recorded in `postgresql_database_issues.md` | no driver strips them, so there is nothing to record | Verified |
| The first write after a start measured, explained, and removed | `BufferedWritesBenchmarkIT`: max 16 to 24 ms instead of 0.3 to 0.9 s; `ObjectStorageBufferedWriteLogTest.startsAfterTheObjectsOfAnEarlierLogOfTheSameTermWithoutTryingTheirKeys`; `doc/experiments/buffered-asynchronous-writes.md` | Verified |
| The demo slice's documents exist and are traced | `req~rewind-bank.write-the-card-feed-from-three-clients~1` with `scn~rewind-bank.writes-the-card-feed-from-every-client~1` (`@pending` until the demo has its clients); the trace | Verified |
| A pooled `sgc-jdbc` connection writes asynchronously after a synchronous commit | `scn~write-intake.write-mode-dispatcher-writes-asynchronously-after-a-synchronous-commit-on-a-pooled-connection~1` | Verified |
