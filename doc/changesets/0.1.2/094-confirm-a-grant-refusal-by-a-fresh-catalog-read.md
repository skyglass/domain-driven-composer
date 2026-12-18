# GH-94 Confirm a Grant Refusal by a Fresh Catalog Read

**Milestone:** OS-1

## Goal

A client whose role the DBA just granted a privilege can write asynchronously at once: today the instance group's grant
snapshot refuses the write with `E-SGC-122` until its next refresh, up to `sgc.gateway.authorization.snapshot-interval`
(10 s by default), although PostgreSQL would take it (found by the scoped check of GH-84, where an earlier scenario's
snapshot refused a later one's writes; maintainer, 2026-12-18: "confirm all").

## Design

* A write the snapshot would refuse is decided again from the grants read at once through the catalog login, as a write
  whose schema, table, or columns the snapshot does not know is decided today (ADR-146); a write the fresh grants allow is
  taken, and the fresh grants are recorded in the instance group, so every instance decides alike afterwards.
* The fresh read is bounded per schema (at most one read per schema in flight, and one per
  `sgc.gateway.authorization.snapshot-min-interval`, a new setting, after a refusal), so a client that keeps sending refused writes
  cannot load the catalog.
* A write the fresh grants still refuse is refused with `E-SGC-122` as today.
* **A failed fresh read (R1, maintainer, 2026-12-18: "confirm all"):** when the catalog cannot be read, the snapshot's
  refusal stands (`42501`, `E-SGC-122`), and the gateway logs `W-SGC-129`.
* **The bound is per instance (R2, maintainer, 2026-12-18: "confirm all"):** each instance reads a schema's grants at most
  once per `snapshot-min-interval`, so a group of N instances reads at most N times per interval; the Design and the
  user guide say so.
* **Who acted (H1, maintainer, 2026-12-18: "confirm all", from a client library's handoff):** an asynchronous write is
  applied with the gateway's apply login, so `current_user`, `session_user`, and a column default that reads them
  name the gateway, not the client; the user guide tells a client to write the acting login as a value.
* **The default bound (A1, maintainer, 2026-12-18: "confirm all"):** `snapshot-min-interval` is `1s` by default.
* **A write while a fresh read runs (A2, maintainer, 2026-12-18: "confirm all"):** it waits for that read and is decided
  by its result; a write later in the interval is decided by the snapshot, which that read already updated.
* **The refusal's mitigation (A3, maintainer, 2026-12-18: "confirm all"):** `E-SGC-122` says "Ask the DBA to grant the
  privilege, then send the write again." The bound covers only this re-decision; the read at once of a missing, old, or
  incomplete snapshot (`E-SGC-125`) stays as it is, and a refusal by grants that were read at once for the same write
  is not read again.
* **The rule's owner:** the domain service `FreshGrantReads` (`dom~fresh-grant-reads~1`) decides whether a fresh read
  of a schema may start; the use case `grant-snapshot-refresher` runs it, and its scenarios show the re-decision.

## Dependencies

* `decide-asynchronous-writes-by-grant-snapshots` (GH-82)

## Demo Slice (Rewind Bank)

The DBA grants the teller `INSERT` on a new table; the teller's next asynchronous insert is taken at once.

## Acceptance Criteria

* A write refused by a snapshot older than a grant is taken after a fresh read, and the fresh grants are in the instance
  group.
* A write the fresh grants refuse is refused with `42501` and `E-SGC-122`.
* The scenario `scn~access.grant-snapshot-refresher-keeps-the-snapshot-when-postgresql-cannot-be-read~1` ("Keep the grant
  snapshot when PostgreSQL's catalog cannot be read") passes reliably: it failed once on 2026-12-18 when every feature
  ran in one JVM (the snapshot no longer held the expected grants), and passed in the scoped check; its cause is found
  and fixed (maintainer, 2026-12-18: "fix it in the next pr").
* Repeated refused writes read the catalog at most once per schema per `snapshot-min-interval` on each instance; the
  setting is documented with its default and that the bound is per instance.
* When the fresh read fails, the snapshot's refusal stands with `42501` and `E-SGC-122`, and `W-SGC-129` is logged.
* The user guide says that an asynchronous write's `current_user` and `session_user` name the apply login, and to write
  the acting login as a value.

## Tasks

- [x] Write the scenarios of `grant-snapshot-refresher`, red first.
- [x] Decide a refusal again from fresh grants; unit tests for the bound.
- [x] Find and fix the cause of the flaky scenario "Keep the grant snapshot when PostgreSQL's catalog cannot be read":
  run its feature after the other features in one JVM until it fails, then make its precondition independent of
  what earlier scenarios and the leader's periodic refresh leave in the snapshot.
- [x] Run the product discovery review before committing a visible change.
- [ ] Run `scripts/local-ci.sh --affected`, and Sonar in the final pre-merge check; record the acceptance evidence.

## Trace Targets

* `dsn~grant-snapshot-as-events~1`

## Acceptance Evidence

| Acceptance criterion | Evidence | Status |
|---|---|---|
| A write refused by a snapshot older than a grant is taken after a fresh read, and the fresh grants are in the instance group | `scn~access.grant-snapshot-refresher-takes-a-write-once-a-fresh-read-shows-the-grant~1` (red before the change, green after), `GrantSnapshotRefresherUseCaseTest.aWriteTheSnapshotRefusesIsTakenOnceAFreshReadShowsTheGrant` | Verified |
| A write the fresh grants refuse is refused with `42501` and `E-SGC-122` | `scn~access.grant-snapshot-refresher-refuses-a-write-the-fresh-grants-refuse~1` | Verified |
| The flaky scenario passes reliably; its cause is found and fixed | cause: "the leader refreshed the grant snapshot" waited only for any snapshot, while the leader's job (every second in tests) and earlier scenarios' entries apply asynchronously (Planning Audit); fix: the step waits for its own refresh, and the Then checks the grants and that no refresh after the rotation changed them; the feature passed alone and with every feature in one JVM in the scoped check | Verified |
| Repeated refused writes read the catalog at most once per schema per `snapshot-min-interval` on each instance; the setting is documented with its default and the per-instance bound | `dom~fresh-grant-reads~1` scenarios in `FreshGrantReadsDomainAcceptanceTest`, `GrantSnapshotRefresherUseCaseTest.aSchemaIsReadAgainForARefusalAtMostOncePerMinimumInterval` and `aWriteThatComesWhileAFreshReadRunsWaitsForIt`; user guide settings table (`1s`, per instance) | Verified |
| When the fresh read fails, the refusal stands with `42501` and `E-SGC-122`, and `W-SGC-129` is logged | `scn~access.grant-snapshot-refresher-keeps-the-refusal-when-the-fresh-read-fails~1`, `GrantSnapshotRefresherUseCaseTest.aFailedFreshReadKeepsTheSnapshotsRefusal` (the `W-SGC-129` warning in `readAtOnce`) | Verified |
| The user guide says that an asynchronous write's `current_user` and `session_user` name the apply login, and to write the acting login as a value | `doc/user-guide/README.md`, "The apply of the write log" | Verified |

## Planning Audit

Overall: PASS

Sources read: `AGENTS.md`, this issue, ADR-146 `dsn~grant-snapshot-as-events~1`, GH-82
(`decide-asynchronous-writes-by-grant-snapshots`), `GrantSnapshotRefresherUseCase`, `GrantSnapshot`,
`InstanceGroupGrantSnapshots`, `GrantSnapshotRefreshJob`, the feature `grant-snapshot-refresher` and its glue,
`grant_snapshot.md`, `affects_authentication_authorization.md`, the user guide (`README.md`, settings and
`E-SGC-122`; `set-up-the-database.md`), and the test settings (`snapshot-interval=1s`, `snapshot-max-age=5s`).

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | criteria 1, 2, 5 get scenarios of `grant-snapshot-refresher`; the bound (4) a `dom` item; the flake (3) and the user guide (6) are Tasks | |
| trace-targets-exist | REQUIRED | PASS | ADR-146 exists, `draft` | |
| dependencies-done | REQUIRED | PASS | GH-82 is done | |
| open-questions-resolved | REQUIRED | PASS | A1 to A3 confirmed on 2026-12-18 and written into the Design | |
| scope-stays-in-bounds | FLAG | PASS | | |
| failure-paths-tested | FLAG | PASS | a failed fresh read (R1), fresh grants that still refuse | |
| scales-without-architecture-change | FLAG | PASS | the bound is per instance (R2); the fresh grants go to the instance group | |
| events-stay-the-source-of-truth | FLAG | PASS | fresh grants are recorded as `grant-snapshot` entries | |
| built-as-the-gateways-own-client | FLAG | PASS | | |
| contract-derived-before-code | FLAG | PASS | see the contract below | |

**Contract of the re-decision:** precondition: the snapshot covers the write and refuses it with `E-SGC-122`.
Postcondition: the write is decided by grants no older than the refusal; fresh grants that allow it are recorded in the
instance group before it is taken. Invariant: per instance and schema, at most one catalog read in flight and at most one
started per `snapshot-min-interval`. Interruption: a read that fails or is cut off leaves the snapshot unchanged and
the refusal standing (R1); a recorded entry whose proposal fails is proposed again by the next refresh, as today.

**Cause of the flaky scenario (found by reading, to be confirmed by a run):** in the integration tests the leader's job
refreshes every second and its entries apply asynchronously, and earlier scenarios leave `card_feed`'s entries in the
instance group. "the leader refreshed the grant snapshot" waits only until some snapshot exists, so it can capture an
earlier scenario's snapshot, or one that an in-flight `grant-snapshot-refreshed` entry of the job, read just before the
password rotation, changes afterwards; the Then then finds a newer refresh time or other grants. Fix in the glue: wait
until the snapshot holds this refresh (its refresh time not before the step's start, and the granted `INSERT`), and
check that no refresh after the rotation changed it (grants equal, refresh time not after the rotation) instead of
equality with a snapshot captured before an in-flight entry applied.

**Questions A1 to A3** (confirmed by the maintainer, 2026-12-18: "confirm all"):

* **A1 (default of `snapshot-min-interval`):** proposed `1s`: a refused client waits at most a second after a grant,
  and a client that keeps sending refused writes causes at most one catalog read per second per schema and instance.
* **A2 (a write while a read is in flight):** proposed: it waits for that read and is decided by its result, so two
  writes right after a grant are both taken with one read; a write inside the interval after a finished read is decided
  by the snapshot, which that read already updated.
* **A3 (the refusal's mitigation, a visible change):** `E-SGC-122` says today that the gateway takes the write "once its
  next grant snapshot shows it (snapshot-interval)"; proposed: "Ask the DBA to grant the privilege, then send the write
  again." The bound covers only this re-decision; the read at once of a missing, old, or incomplete snapshot (`E-SGC-125`)
  stays as it is.
