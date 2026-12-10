# Audit Administrator Actions Through the Admin REST API

**Milestone:** OS-1

## Goal

Let an administrator change settings through the admin REST API and list every change, which is the event history of the changed aggregates, with problem-detail errors.

## Design (proposed, to be confirmed with the maintainer)

* `/v1/settings` (list, get, `PATCH` with an update mask, ADR-25) and `/v1/administrator-actions` (list), designed with `design-rest-endpoint`; the administrator's name comes from the token.
* One `ApiExceptionHandler` answers problem details with error codes and mitigations (ADR-16).
* Each controller delegates to one use case (ADR-21).
* **Open threats of the OWASP review (maintainer, 2026-12-08):** A09; each becomes a threat with its decision in
  its assessment area, and its row in `doc/design/security_considerations.md` names the threat (ADR-167).

## Dependencies

* `keep-the-gateways-configuration-as-events-in-a-configuration-database`
* `log-in-with-an-openid-token-through-the-postgresql-protocol`

## Demo Slice (Rewind Bank)

The bank's administrator actions are audited.

## Acceptance Criteria

* The scenarios of `administrator-action-recorder` and `error-answerer` pass.
* The demo slice's documents or generated artifacts exist and are traced.

## Tasks

- [ ] Write the endpoints, use cases, and the handler.
- [ ] Promote ADR-16, ADR-21, ADR-25 to `draft`.
- [ ] Run the product discovery review before committing a visible change.
- [ ] Run `scripts/local-ci.sh --affected`, and Sonar in the final pre-merge check; record the acceptance evidence.

## Trace Targets

* req~audit-administrator-actions~1
* req~answer-errors-with-codes-and-mitigations~1
* dsn~problem-details-for-errors~1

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
