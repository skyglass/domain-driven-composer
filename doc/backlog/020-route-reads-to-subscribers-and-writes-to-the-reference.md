# Route Reads to Subscribers and Writes to the Reference

**Milestone:** OS-1

## Goal

Scale reads out to caught-up subscribers while every session still reads its own writes.

## Design (proposed, to be confirmed with the maintainer)

* `StatementRoute` from the session's transaction state and `SqlDialect.isProvenReadOnly` (ADR-84); the session's last write position comes from the journal entry of its last commit; subscribers report their applied position.
* Uncertain statements, explicit transactions, and sessions without a caught-up subscriber go to the reference.

## Dependencies

* `verify-every-replicated-transaction-by-a-chained-checksum`
* `serve-many-sessions-with-few-database-connections`

## Demo Slice (Rewind Bank)

`@component`: `read-balances-from-the-replica` passes.

## Acceptance Criteria

* The scenarios of `statement-router` pass.
* The demo slice works at its test level, and its scenarios are no longer `@pending`.

## Tasks

- [ ] Write the classifier, the routing, and the tests.
- [ ] Promote ADR-84 to `draft`.
- [ ] Run the product discovery review before committing a visible change.
- [ ] Run `scripts/local-ci.sh --affected`, and Sonar in the final pre-merge check; record the acceptance evidence.

## Trace Targets

* req~route-reads-to-subscribers-and-writes-to-the-reference~1
* dsn~read-write-routing~1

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
