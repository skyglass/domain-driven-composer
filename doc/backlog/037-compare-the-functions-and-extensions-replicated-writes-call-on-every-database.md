# Compare the Functions and Extensions Replicated Writes Call on Every Database

**Milestone:** OS-3

## Goal

Make sure a function that a replicated write calls computes the same result on every database: its definition, and the version of the extension it comes from, are compared between the reference and every subscriber (review of the reference setup, maintainer, 2026-12-08).

## Design (proposed, to be confirmed with the maintainer)

* The structure comparison of `replicate-a-replicable-schema-to-a-subscriber-database` includes the definitions of the functions a replicable schema's writes call and the versions of their extensions; a difference turns that schema's readiness down.

## Dependencies

* `replicate-a-replicable-schema-to-a-subscriber-database`

## Demo Slice (Rewind Bank)

A subscriber with an older version of an extension is reported before it applies a write that calls it.

## Acceptance Criteria

* A different function definition or extension version is reported with an error code and a mitigation, and the schema stops applying.

## Tasks

- [ ] Write the comparison and its tests.
- [ ] Run the product discovery review before committing a visible change.
- [ ] Run `scripts/local-ci.sh --affected`, and Sonar in the final pre-merge check; record the acceptance evidence.

## Trace Targets

* dsn~schemas-declared-only-with-sql~1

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
