# GH-11 Share One PostgreSQL Container Across Test JVMs

**Milestone:** OS-1

## Goal

Give every integration test one PostgreSQL 18 container per build, reused by both test JVMs, without the three pitfalls that create a second container or purge a running test's data.

## Design

The testing framework of ADR-35 in `ddc-test-support`:

* `SharedTestDatabase` starts or reuses the container with `withReuse(true)` under `BuildLock`, and only then lets a
  test call `Testcontainers.exposeHostPorts` (port forwarding changes the reuse hash).
* `BuildLock`: a file lock in `target/`, shared by the test JVMs of one build (maintainer, 2026-12-07: the reference
  setup).
* `OncePerBuildPurge`: the purge is recorded in `target/`, so the build is identified by its `target/` folder; a JVM
  that created the container fresh counts the purge as done, and a second JVM never purges during the first one's
  tests; `mvn clean` purges again.
* `TestNetwork` creates `ddc_test_network` and treats a `409 Conflict` as success by looking the network up by name.
* `DatabaseCollisions` repeats a statement that collided with another JVM's change of roles, grants, or schemas.
* `SharedTestDatabase.passwordReference()` writes the password file under `BuildLock` to a temporary file and moves
  it into place atomically, so a JVM never reads it half written (maintainer, 2026-12-07).
* Failsafe runs the integration tests in groups by Docker environment, each in two JVMs: the shared database, then
  `Keycloak`, then `ReverseProxy` (Traefik, Vault, and other containers of their own). This issue adds both groups;
  `Keycloak` stays empty until `share-a-real-keycloak-and-vault-in-the-test-environment`. Both leave out
  `**/*CucumberIT.java`, because a Cucumber suite that finds no scenario of its group fails (ADR-7, maintainer,
  2026-12-07).
* The Daily CI runs on a fresh runner, so it starts the container once and reuses it across its JVMs, by the same rules.
* `scripts/testcontainers-env.sh` finds Docker or the rootless podman socket (done in GH-1).

## Dependencies

* `bootstrap-the-spec-driven-project`

## Demo Slice (Rewind Bank)

`RewindBankCucumberIT` will run on the shared container.

## Acceptance Criteria

* Two test JVMs of one build use one container (`SharedTestDatabaseIT` counts containers by reuse hash).
* A JVM that starts second never purges the database (`SharedTestDatabaseTest`).
* Two JVMs creating the network at once both succeed.
* A statement that collides with another JVM's grant is repeated and succeeds (`DatabaseCollisionsTest`).
* Two JVMs writing the password file at once never leave it half written (`SharedTestDatabaseTest`).
* The `Keycloak` and `ReverseProxy` groups run after the shared-database group, each in two JVMs.
* The demo slice's documents or generated artifacts exist and are traced.

## Tasks

- [x] Write `BuildLock`, `OncePerBuildPurge`, `SharedTestDatabase`, `TestNetwork`, `DatabaseCollisions`, and their tests;
      write the password file atomically under `BuildLock`.
- [x] Add the Failsafe groups by Docker environment.
- [x] Trace the new tests to `dsn~shared-test-database-container~1` (ADR-35 is `draft` since GH-1).
- [x] Document the rules in `manage-test-docker` (done) and the developer guide.
- [x] Run the product discovery review before committing a visible change.
- [x] Run `scripts/local-ci.sh --affected --sonar`; record the acceptance evidence.

## Trace Targets

* dsn~shared-test-database-container~1

## Acceptance Evidence

| Acceptance criterion | Evidence | Status |
|---|---|---|
| Two test JVMs of one build use one container | `SharedTestDatabaseIT.theTestJvmsOfABuildUseOneContainer`: one running container of the reuse hash, on `ddc_test_network` as `ddc-postgresql` (`[itest -> dsn~shared-test-database-container~1]`), passed in both modules' Failsafe JVMs | Verified |
| A JVM that starts second never purges the database | `SharedTestDatabaseTest.aJvmThatStartsSecondNeverPurges`, `OncePerBuildPurgeTest` (5 tests, eight forks at once purge once, a clean build purges again) | Verified |
| Two JVMs creating the network at once both succeed | `SharedNetworkIT.twoJvmsCreatingTheNetworkAtOnceBothSucceed` (the second create's `409 Conflict` finds the first one's network) | Verified |
| A statement that collides with another JVM's grant is repeated and succeeds | `DatabaseCollisionsTest` (5 tests: `tuple concurrently updated`, `40001`, `40P01` repeated; another failure at once), and `SharedTestDatabaseIT.twoJvmsChangingGrantsAtOnceBothSucceed` on the real PostgreSQL | Verified |
| Two JVMs writing the password file at once never leave it half written | `SharedTestDatabaseTest.twoWritersNeverLeaveThePasswordFileHalfWritten` (a reader sees only the whole password, mode `rw-------`) | Verified |
| The `Keycloak` and `ReverseProxy` groups run after the shared-database group, each in two JVMs | `parent/pom.xml`, executions `keycloak-group` and `reverse-proxy-group` (fork count 2, own summary files), each skipped until a module turns it on, so an empty group does not warn; the gateway ran 14 integration tests in the shared-database group, then `ReverseProxy` (the tagged fixture), then the Cucumber suite in its own JVM; `Keycloak` is turned on by `share-a-real-keycloak-and-vault-in-the-test-environment` | Verified |
| The demo slice's documents or generated artifacts exist and are traced | `RewindBankCucumberIT` is planned in `ddc-demo` (`doc/design/testing_strategy.md`, `prove-rewind-banks-rules-with-given-when-then-scenarios`) and inherits these groups and the shared container from the parent POM; the trace found no defects | Verified |

## Planning Audit

Overall: PASS

Sources read: AGENTS.md, PLAN.md, doc/developer_guide.md, ADR-34, ADR-35, the `manage-test-docker` and
`write-integration-and-end-to-end-tests` skills, parent/pom.xml (Failsafe with two forks), ddc-gateway/pom.xml,
`SharedTestDatabase` and `GatewayApplicationIT` of GH-1, `scripts/testcontainers-env.sh`, `.github/workflows/daily-ci.yml`,
and the reference testing framework the maintainer named; gap review of the merge of GH-1 (2026-12-07).

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | every criterion names its test, all trace to `dsn~shared-test-database-container~1` | |
| trace-targets-exist | REQUIRED | PASS | ADR-35 exists, `proposed` | |
| dependencies-done | REQUIRED | PASS | GH-1 is complete | |
| open-questions-resolved | REQUIRED | PASS | the lock and the purge marker live in `target/`, the build is its `target/` folder, the Daily CI follows the same rules (G1 to G3, by the reference setup) | |
| scope-stays-in-bounds | FLAG | PASS | test infrastructure only | |
| failure-paths-tested | FLAG | PASS | a second JVM, a concurrent network creation, and a collision are tested | |
| scales-without-architecture-change | FLAG | PASS | the fork count is a property; more JVMs use the same lock | |
| events-stay-the-source-of-truth | FLAG | PASS | not affected | |
| built-as-the-gateways-own-client | FLAG | PASS | not affected | |
