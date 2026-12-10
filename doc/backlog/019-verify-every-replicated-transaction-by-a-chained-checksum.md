# Verify Every Replicated Transaction by a Chained Checksum

**Milestone:** OS-1

## Goal

Make the replicated event log tamper-evident: every journal entry carries a checksum chained to the previous one, and each subscriber verifies it from the rows it applied.

## Design (proposed, to be confirmed with the maintainer)

* `SqlDialect.canonicalRow` gives the canonical text of a row; `TransactionChecksum` is SHA-256 over the previous checksum and the transaction's canonical rows in key order (ADR-80).
* The subscriber computes the checksum in the apply transaction and stops at the first difference, with the entry and the differing rows; the reference and its clients are not affected.
* An unreachable subscriber does not delay saves; it catches up in order.
* **Phase 2 of the build order** (maintainer, 2026-12-09): no dependency on `detect-state-changes-by-a-hashdiff-of-each-state-row`, which come with event sourcing in phase 3; the checksum covers each transaction of the log and the rows it changed, without the state rows of event sourcing.

## Dependencies

* `replicate-a-replicable-schema-to-a-subscriber-database`

## Demo Slice (Rewind Bank)

`@component`: `replicate-every-transaction` passes, with the direct write detected.

## Acceptance Criteria

* The scenarios of `transaction-checksum-verifier` pass.
* The demo slice works at its test level, and its scenarios are no longer `@pending`.

## Tasks

- [ ] Write the canonical form, the checksum, and the verification.
- [ ] Promote ADR-80 to `draft`.
- [ ] Run the product discovery review before committing a visible change.
- [ ] Run `scripts/local-ci.sh --affected`, and Sonar in the final pre-merge check; record the acceptance evidence.

## Trace Targets

* req~verify-every-replicated-transaction-by-its-checksum~1
* dsn~chained-transaction-checksum~1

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
