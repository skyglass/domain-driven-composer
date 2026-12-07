# Share One PostgreSQL Container Across Test JVMs

**Milestone:** OS-1

## Goal

Give every integration test one PostgreSQL 18 container per build, reused by both test JVMs, without the three pitfalls that create a second container or purge a running test's data.

## Design (proposed, to be confirmed with the maintainer)

* `SharedTestDatabase` in `ddc-test-support` locks `shared-test-database.lock`, starts or reuses the container with `withReuse(true)`, and only then lets a test call `Testcontainers.exposeHostPorts` (port forwarding changes the reuse hash).
* The once-per-build purge is recorded as a row with the build ID in a table of the container; a JVM that created the container fresh inserts that row itself, so a second JVM never purges during the first one's tests.
* `TestNetwork` creates `ddc_test_network` and treats a `409 Conflict` as success by looking the network up by name.
* `scripts/testcontainers-env.sh` finds Docker or the rootless podman socket.

## Dependencies

* `bootstrap-the-spec-driven-project`

## Demo Slice (Rewind Bank)

`RewindBankCucumberIT` will run on the shared container.

## Acceptance Criteria

* Two test JVMs of one build use one container (`SharedTestDatabaseIT` counts containers by reuse hash).
* A JVM that starts second never purges the database (`SharedTestDatabaseTest`).
* Two JVMs creating the network at once both succeed.
* The demo slice's documents or generated artifacts exist and are traced.

## Tasks

- [ ] Write `SharedTestDatabase`, `TestNetwork`, and their tests.
- [ ] Promote ADR-35 to `draft`.
- [ ] Document the rules in `manage-test-docker` (done) and the developer guide.
- [ ] Run the product discovery review before committing a visible change.
- [ ] Run `scripts/local-ci.sh --affected --sonar`; record the acceptance evidence.

## Trace Targets

* dsn~shared-test-database-container~1

## Planning Audit

Overall: FAIL

Sources read: AGENTS.md, PLAN.md, doc/developer_guide.md, ADR-34, ADR-35, the `manage-test-docker` and
`write-integration-and-end-to-end-tests` skills, parent/pom.xml (Failsafe with two forks), ddc-gateway/pom.xml,
`SharedTestDatabase` and `GatewayApplicationIT` of GH-1, `scripts/testcontainers-env.sh`, `.github/workflows/daily-ci.yml`;
gap review of the merge of GH-1 (2026-12-07).

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | every criterion names its test, all trace to `dsn~shared-test-database-container~1` | |
| trace-targets-exist | REQUIRED | PASS | ADR-35 exists, `proposed` | |
| dependencies-done | REQUIRED | PASS | GH-1 is merged with this review | |
| open-questions-resolved | REQUIRED | FAIL | the lock's place, the build ID, and reuse in the Daily CI are undecided (G1 to G3) | this changeset, after the maintainer's answers |
| scope-stays-in-bounds | FLAG | PASS | test infrastructure only; `testcontainers-env.sh` already exists from GH-1 (G4) | |
| failure-paths-tested | FLAG | PASS | a second JVM, a concurrent network creation, and a stale container from another branch are tested | |
| scales-without-architecture-change | FLAG | PASS | the fork count is a property; more JVMs use the same lock | |
| events-stay-the-source-of-truth | FLAG | PASS | not affected | |
| built-as-the-gateways-own-client | FLAG | PASS | not affected | |
