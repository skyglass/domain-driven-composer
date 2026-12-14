# Capture the Expected Warnings of the Tests Instead of Printing Them

**Milestone:** OS-1

## Goal

Make a green scoped check print no warning line, so that a new warning stands out at once. The scoped check of
`use-dbeaver-and-cloudbeaver-with-ddc-jdbc` on 2026-12-11 passed with 7 warning lines in its `verify` step, none of
them caused by that pull request (maintainer, 2026-12-11: "confirm all", a backlog issue of their own).

## Design (proposed, to be confirmed with the maintainer)

* **Warnings the tests provoke on purpose** are captured and asserted by the test that provokes them, never printed:
  `W-DDC-4` (a job's run failed), `W-DDC-5` (a task failed), `W-DDC-6` (a failed publication passed its retention), and
  `W-DDC-15` (a secret cannot be read from Vault).
* **The isolation fixtures** `TaggedContainerIT` and `UntaggedContainerIT`, which an architecture test runs on purpose,
  are skipped in the ordinary run without a `[WARNING] Tests run: ... Skipped` line: left out of the Failsafe run by
  their tag instead of being skipped inside it.
* **`PostgresqlProviderCompatibilityIT` skips 2 of its 36 tests,** which the run reports as a warning line: run them,
  or leave them out of the suite with the reason, instead of skipping them inside it.
* **The database image's `initdb` notice**, echoed by Testcontainers' Docker client at debug level, stays out of the
  test log: the Docker client's wire logger logs at info level in the tests.
* **Security:** none.

## Dependencies

None.

## Demo Slice (Rewind Bank)

None: a change to the build only.

## Acceptance Criteria

* `scripts/local-ci.sh --affected` with every integration test reports 0 warning lines in `verify`.
* Each of the four gateway warnings is asserted by the test that provokes it.

## Tasks

- [ ] Capture and assert the four warnings in their tests.
- [ ] Leave the isolation fixtures out of the ordinary Failsafe run by their tag.
- [ ] Set the level of the Docker client's wire logger in the tests' logging configuration.
- [ ] Run `scripts/local-ci.sh --affected` and record the warning count.

## Trace Targets

None: no requirement changes.
