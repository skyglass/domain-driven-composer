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
* The demo slice works at its test level, and its scenarios are no longer `@pending`.

## Tasks

- [ ] Write `SharedTestDatabase`, `TestNetwork`, and their tests.
- [ ] Promote ADR-35 to `draft`.
- [ ] Document the rules in `manage-test-docker` (done) and the developer guide.
- [ ] Run the product discovery review before committing a visible change.
- [ ] Run `scripts/local-ci.sh --affected --sonar`; record the acceptance evidence.

## Trace Targets

* dsn~shared-test-database-container~1

## Planning Audit

Overall: PENDING

Sources read: none yet; the first workflow step of this issue completes the audit.

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PENDING | | |
| trace-targets-exist | REQUIRED | PENDING | | |
| dependencies-done | REQUIRED | PENDING | | |
| open-questions-resolved | REQUIRED | PENDING | | |
| scope-stays-in-bounds | FLAG | PENDING | | |
| failure-paths-tested | FLAG | PENDING | | |
| scales-without-architecture-change | FLAG | PENDING | | |
| events-stay-the-source-of-truth | FLAG | PENDING | | |
| built-as-the-gateways-own-client | FLAG | PENDING | | |
