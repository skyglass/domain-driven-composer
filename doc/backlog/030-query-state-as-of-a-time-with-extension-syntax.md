# Query State as of a Time with Extension Syntax

**Milestone:** OS-3

## Goal

Offer `SELECT ... FROM <aggregate> AS OF TIMESTAMP '...'` and `SELECT * FROM STREAM <id>` through the gateway, rewritten into the dialect's SQL.

## Design (proposed, to be confirmed with the maintainer)

* A small ANTLR grammar recognises only these statements; everything else passes through (ADR-66).

## Dependencies

* `publish-domain-schemas-and-translate-event-sourcing-messages`

## Acceptance Criteria

* The rewritten statement returns the same rows as the hand-written SQL.

## Tasks

- [ ] Specify the requirement and its scenarios first.
- [ ] Promote ADR-66 to `draft`.
- [ ] Run the product discovery review before committing a visible change.
- [ ] Run `scripts/local-ci.sh --affected`, and Sonar in the final pre-merge check; record the acceptance evidence.

## Trace Targets

* dsn~antlr-grammar-for-extension-statements~1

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
