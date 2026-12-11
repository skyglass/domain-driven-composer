# Keep an Append-Only Audit Ledger Schema

**Milestone:** OS-3

## Goal

Offer finance and compliance teams a tamper-evident, append-only schema: rows can only be added, every row is in the transaction log's hash chain, and anyone can verify that nothing was changed (review of the reference setup, maintainer, 2026-12-08).

## Design (proposed, to be confirmed with the maintainer)

* A schema mode of ADR-173 that refuses `UPDATE` and `DELETE`, chains every row into the log's checksum (ADR-80), and offers a verification statement.
* **Proving one entry (H9, only when an outside auditor asks):** a hash tree per period proves one entry without handing
  over the ledger.

## Dependencies

* `verify-every-replicated-transaction-by-a-chained-checksum`

## Demo Slice (Rewind Bank)

Rewind Bank keeps its regulatory ledger in such a schema, and a verification after a manual change in PostgreSQL shows the broken link.

## Acceptance Criteria

* Changes other than appends are refused, and a verification finds any row changed outside the gateway.

## Tasks

- [ ] Write the schema mode, the verification, and the tests.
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
