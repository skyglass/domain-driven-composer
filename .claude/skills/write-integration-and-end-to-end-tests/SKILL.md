---
name: write-integration-and-end-to-end-tests
description: Write an integration or end-to-end test of the gateway - choose what kind of test proves the claim, declare the test's database setup (users, roles, grants, schemas) in a DBA fixture of its own, keep it fast and isolated on the shared PostgreSQL, tag it Slow or put it in its own group when it must, and clean up. Use before writing or changing a test under ddc-gateway/src/test that talks to PostgreSQL, Spring, or another container.
---

# Write integration and end-to-end tests

Integration tests run real PostgreSQL and real Spring wiring; replace only what is outside the test's claim (remote
services, the clock, randomness). `implement-issue` ("Choosing unit or integration tests") decides between unit and
integration tests; this skill is how to write the integration side.

## Which kind of test proves what

**Test levels (ADR-97, `doc/design/testing_strategy.md`).** Pick the level from the trace item: a `dom` rule runs
`@domain` with `AggregateScenario` (ADR-96); a use case `@integration` on the shared PostgreSQL; behavior across the
gateway `@component`; a process end to end. Give a scenario every level tag that adds proof, and let each level's
runner bind its own glue. Grow each issue's Rewind Bank slice first (its `## Demo Slice`).

| Claim | Test | Where |
|---|---|---|
| A business rule of a domain class | Unit acceptance test: a domain scenario, no Spring, no PostgreSQL | `<domain_class>.feature`, `*DomainAcceptanceTest` (`specify-domain-classes`) |
| What an actor sees through one use case, one transaction | Integration acceptance test: a use-case scenario in Cucumber | `GatewayCucumberIT` (`reconcile-acceptance-tests`) |
| A workflow of several use cases within one bounded context | Component acceptance test of its domain process: real business logic, stand-ins for the neighbours | `S<NN>-<slug>.feature` beside the domain process, `<Process>ComponentAcceptanceTest` (`implement-issue`, "Every test has a job") |
| An adapter against PostgreSQL (SQL, dictionary, transactions) | Integration test: JUnit `*IT` on the shared PostgreSQL | the adapter's test package |
| A stand-in answers as the real system does (`FakeDatabase`, the Keycloak stand-in) | Contract test: the same interactions against the stand-in and the real system | the adapter's test package |
| A whole persona flow | `EndToEndScenariosIT` | `maintain-end-to-end-scenarios` |
| A technical rule (layout, architecture) | ArchUnit or a build check | `enforce-architecture-rules` |

## Probe the database first (maintainer, 2026-12-14)

* **Probe before the design:** when a design relies on what the database or its driver does (what a failed statement,
  a failed JDBC batch, or a conflict rolls back; what update counts a driver reports), write the probe IT before the
  design, and record a difference from the documentation with `document-database-issue`.
* **Keep the probe as a regression IT:** turn it into an asserting IT that names the ADR to revisit when it turns red,
  so a database or driver upgrade that changes the behavior fails the build instead of the design.
* **Check per error class:** a statement-level failure and a transaction-level rollback need different recoveries,
  even when both name their statement; probe each class the design handles.
* **Prove "nothing is written" twice:** structurally, by an architecture test on the path's dependencies, and by
  counting, with commit-counting connection proxies in a component IT.
* **Plan the tests before the first run:** a domain scenario per rule, unit tests for an adapter's branches with a
  scripted JDBC stand-in, ITs on the real database for the database's behavior, a component IT for a claim across
  contexts, and `Slow` above about 5 s.

## Declare the test's database setup: a DBA fixture

The gateway creates no user, role, grant, or system value, and has no DBA connection (ADR-59). A test does what the DBA
does, in a DBA fixture of its own scenario, as the test container's DBA:

* **Users, roles, and grants:** create them with SQL before the test, as `FreshDatabaseSetupIT` applies the setup page
  or as a test creates its own `CREATE USER ...` and `GRANT ...`; drop them after the test, also after a failure.
* **Token logins:** a Keycloak account of the test's own and a PostgreSQL role mapped to its subject (see "Slow and
  isolated").
* **Schemas and their tables:** the test creates them as DBA, with the grants its access model declares
  (`FreshDatabaseSetupIT` applies the setup page's replicable-schema part).
* **Names:** every user, role, and schema gets the test's suffix, so two JVMs never meet (ADR-35).
* **Session parameters:** the gateway's connections set the declared values. A test never changes the shared
  container's system values (see "Slow and isolated").

## Fast, reused, isolated

* One PostgreSQL container per build, reused (`SharedTestDatabase`); never start another one for one test.
* Isolate by data: unique suffixes for users, roles, schemas; drop only what the test created.
* Spring contexts: keep the same configuration as other tests so the context cache reuses them; no `@DirtiesContext`.
* Wait with Awaitility, never `Thread.sleep` for a condition; keep data small.

## Slow and isolated groups

* Every test counts against the time budget of `AGENTS.md` ("Time budget of a test run"): the scoped check about 7
  minutes, and runs with `Slow` tests up to 30; report a new test's own time when it moves either toward its limit, and
  warn the user, with suggested actions, before a run crosses it; shorten tests only after the user confirms.
* Tag `Slow` when the test's own run takes more than about 5 s or it starts a container of its own; add a row to the
  developer guide's table of slow tests.
* A test that must change the shared PostgreSQL's **system values** carries `DatabaseSystemSettings` and `Slow`: it runs alone
  in `run-database-system-settings-tests`, after every other test, on the same container, and restores every value
  (ADR-35). A Cucumber scenario uses the tags `@Slow @DatabaseSystemSettings` and runs in `DatabaseSystemSettingsCucumberIT`.
* Tests that share Keycloak are tagged `Keycloak`; tests that start a proxy container are tagged `ReverseProxy`.
* **A token login needs a Keycloak account of the test's own:** the DBA maps one OpenID subject to one database role
  (ADR-61), and the test JVMs share one PostgreSQL and one Keycloak, so a test or scenario that logs in with a token
  creates its account with `KeycloakFixture.newAccount(prefix)`, creates its PostgreSQL role mapped to that account's
  subject, takes its tokens from `accessTokenOf` and `refreshTokenOf`, and deletes the account
  afterwards; never a user of a shared account such as `pia`.

## Prove time travel and replay (ADR-74, ADR-95)

Every event-sourced aggregate, the gateway's own included, has these integration tests on the shared PostgreSQL:

* **Back in time:** after several transitions, `replay(id, upTo)` at a moment between two events equals the state
  that was valid then (`WHERE valid @> t`).
* **Replay:** `rebuildAll()` gives the same state, links, and point-in-time rows as before.
* **Correction:** a correction event in the middle of the history replays every later event, and the result is
  checked against values computed by hand in the scenario. For example, Rewind Bank's balance of 1,045 instead of 55.
* **Once:** redeliver every event to its handler and resend every save or message with its idempotency key, and
  assert one effect (ADR-117).
* **Dead letter:** for a lifecycle that can fail, a parked item keeps its history, a retry replays its events through
  the same handlers, and a discard is an event too.

A test that changes a stored event, or that repairs state with an `UPDATE`, proves the wrong thing: it must fail.

## Clean up

* A test that creates objects itself, as its DBA fixture, drops them in `@AfterEach` by its suffix.
* After Slow or benchmark runs, delete their temporary files (`manage-test-docker`).

## Agents

* **Agents only with permission (maintainer, 2026-12-13):** never start a subagent or parallel agents on your own; ask the maintainer each time and start one only after an explicit yes. Do the work yourself otherwise.
