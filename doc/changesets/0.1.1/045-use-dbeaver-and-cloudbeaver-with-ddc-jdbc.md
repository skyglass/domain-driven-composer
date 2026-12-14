# GH-45 Use DBeaver and CloudBeaver with ddc-jdbc

**Milestone:** OS-1

## Goal

DBeaver and CloudBeaver load `ddc-jdbc` as a custom driver and use a simple schema through the gateway, with a
connection template that names the gateway's host and port and the user's own login: a PostgreSQL password, or a
token. Sliced from
`connect-with-the-jdbc-driver` on 2026-12-10, as the reference project sliced its driver; enough for the first
prototype with CloudBeaver.

## Design (proposed, to be confirmed with the maintainer)

* **A connection template:** the driver class, the URL `jdbc:ddc://<gateway>:443/<database>?provider=postgresql`, and
  two logins, for DBeaver and CloudBeaver: a PostgreSQL password role, and a pasted token (`login=token`), whose expiry
  ends the session with `E-JDBC-31` and its mitigation; the driver has no Keycloak person login (D1, maintainer,
  2026-12-11).
* **Through Traefik:** CloudBeaver reaches the gateway through Traefik, with the TCP entry point of
  `log-in-with-ddc-jdbc-through-traefik-and-keycloak-and-reconnect` (D2).
* **What the tools call:** the metadata the tools read to show schemas, tables, columns, and keys, and a query's
  result grid, through the driver.
* **A CloudBeaver plugin of our own (ADR-199, maintainer, 2026-12-11, option a):** CloudBeaver Community Edition
  adds no driver at run time, neither through its screens nor through its API, and shows only the drivers a plugin
  declares and enables. The new module `ddc-cloudbeaver` builds a plugin, `io.github.skyglass.ddc.cloudbeaver`, whose
  `plugin.xml` declares ddc-jdbc as a driver of DBeaver's generic provider (`ddc:ddc_jdbc`) and enables it, and a
  Dockerfile for CloudBeaver CE with the plugin and the self-contained jar. The probe of 2026-12-11 on CloudBeaver CE
  26.3.0 listed the driver and loaded it through the GraphQL API.
* **Checked through CloudBeaver's own API (C3, maintainer, 2026-12-11):** the test drives CloudBeaver's GraphQL API
  (`/api/gql`) in its container, without a browser: it builds the image with the plugin, creates the
  connection from the template, walks the navigator to the tables, runs a query, reads the result grid, writes a row from the grid, and sees a wrong
  password's refusal with its message and mitigation (D3). The check
  is reusable, so demos 1 to 4 prove their results in CloudBeaver with their own queries.
* **Security:** none beyond `connect-with-the-jdbc-driver`; the template keeps no secret.

## Dependencies

* `log-in-with-ddc-jdbc-through-traefik-and-keycloak-and-reconnect`

## Demo Slice (Rewind Bank)

Ben connects CloudBeaver with the driver and his token and browses Rewind Bank's accounts.

## Acceptance Criteria

* `CloudBeaverWithDdcJdbcIT` (`Slow`): CloudBeaver, in a container, loads the self-contained jar as a custom driver
  through its plugin (ADR-199), connects through Traefik with the template, with a password and with a token, walks the
  navigator to a schema's tables, runs a query, reads the result grid, and writes a row, with a check that demos 1 to 4
  reuse (C3).
* A wrong password shows the gateway's refusal in CloudBeaver with its message and mitigation.
* The user guide's driver page has the DBeaver and CloudBeaver template, and DBeaver connects with it, checked by hand
  once and recorded in this changeset (D4).
* The demo slice's documents or generated artifacts exist and are traced.

## Tasks

- [x] Write the connection template and the user guide's section.
- [x] Write the module `ddc-cloudbeaver`: the plugin and the Dockerfile.
- [x] Write `CloudBeaverWithDdcJdbcIT`.
- [x] Promote ADR-199 to `draft` with its evidence.
- [x] Connect DBeaver with the template by hand, and record the result: the maintainer connected DBeaver with the
  user guide's template on 2026-12-11, and it connects (D4). CloudBeaver's web interface is checked by hand before the
  first demo, in `run-the-first-orientation-scenario-with-rewind-bank` (maintainer, 2026-12-11).
- [x] Run the product discovery review before committing a visible change.
- [x] Run `scripts/local-ci.sh --affected`, and Sonar in the final pre-merge check; record the acceptance evidence.

## Acceptance Evidence

| Acceptance criterion | Evidence | Status |
|---|---|---|
| CloudBeaver in a container loads the self-contained jar through its plugin (ADR-199), connects through Traefik with the template, with a password and with a token, walks the navigator to a schema's tables, runs a query, reads the grid, and writes a row, with a check the demos reuse | `CloudBeaverWithDdcJdbcIT` (`Slow`) on CloudBeaver CE 26.3.0 through its GraphQL API: `benWalksToHisTableReadsItInTheGridAndAddsARowWithHisPassword`, `theBanksApplicationRunsAQueryWithItsPastedToken`, 3 of 3 green; the reusable `CloudBeaver` test fixture; `[itest -> dsn~cloudbeaver-plugin-of-ddc-jdbc~1]` | Verified |
| A wrong password shows the gateway's refusal in CloudBeaver with its message and mitigation | `CloudBeaverWithDdcJdbcIT.aWrongPasswordShowsTheGatewaysRefusalWithWhatToCheck` (`E-DDC-58`, without the password); `NeutralProtocolSessionServerUseCaseTest.refusesARefusedPasswordWithWhatToCheckAndWithoutThePassword` | Verified |
| The user guide has the DBeaver and CloudBeaver template, and DBeaver connects with it, checked by hand | `doc/user-guide/connect-with-the-jdbc-driver.md`, "Connect DBeaver or CloudBeaver"; the maintainer connected DBeaver with it on 2026-12-11 (D4); CloudBeaver's screens are checked by hand before the first demo (`run-the-first-orientation-scenario-with-rewind-bank`) | Verified |
| The demo slice's documents exist and are traced | Rewind Bank's README, step 13 ("an analyst opens the bank in CloudBeaver through the product's JDBC driver"); the plugin's itest above | Verified |

Checks: `scripts/local-ci.sh --affected` passed on 2026-12-11 (integration tests: all, because the POMs and `ddc-jdbc`
changed; verify 243 s), then the recheck of the coverage tests and the Sonar fixes: unit coverage of the 3 changed
classes 95.3% (gate 90%, aim 95%), `CloudBeaverWithDdcJdbcIT` 3 of 3, Grype without findings, Sonar 0 issues and 0
hotspots. Fixed along the way: `E-JDBC-4` named "null" as the cause of an unknown host; a commit whose answer was lost
now reports `E-JDBC-33` with SQLSTATE `08007` (maintainer, 2026-12-11). The 8 warning lines the run printed come from
older tests, not from this change, and go to `capture-the-expected-warnings-of-the-tests-instead-of-printing-them`.

## Trace Targets

* req~connect-with-the-jdbc-driver~1
* dsn~cloudbeaver-plugin-of-ddc-jdbc~1

## Planning Audit

Overall: PASS

Sources read: `AGENTS.md`, `PLAN.md`, the reference project's DBeaver slice, `doc/changesets/0.1.1/039-connect-with-the-jdbc-driver.md`,
`doc/changesets/0.1.1/043-log-in-with-ddc-jdbc-through-traefik-and-keycloak-and-reconnect.md`, `doc/user-guide/connect-with-the-jdbc-driver.md`,
`ddc-jdbc`'s `ConnectionSettings` and `DdcDatabaseMetaData`, ADR-133, ADR-153, ADR-195.

Gap review of 2026-12-11, confirmed by the maintainer ("confirm all"): D1 the template's two logins, D2 through
Traefik, D3 a write and a refusal, D4 DBeaver checked by hand.

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | every criterion proves `req~connect-with-the-jdbc-driver~1` | |
| trace-targets-exist | REQUIRED | PASS | the requirement exists | |
| dependencies-done | REQUIRED | PASS | GH-43 is complete | |
| open-questions-resolved | REQUIRED | PASS | D1 to D4 confirmed | |
| scope-stays-in-bounds | FLAG | PASS | no new driver behaviour; the metadata the navigator reads exists | |
| failure-paths-tested | FLAG | PASS | a wrong password and an expired token (D1, D3) | |
| scales-without-architecture-change | FLAG | PASS | the tools are clients like any other | |
| events-stay-the-source-of-truth | FLAG | PASS | no stored state | |
| built-as-the-gateways-own-client | FLAG | PASS | no lifecycle of the gateway's own | |
