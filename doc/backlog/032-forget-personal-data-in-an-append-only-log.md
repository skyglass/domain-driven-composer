# Forget Personal Data in an Append-Only Log

**Milestone:** OS-2

## Goal

Let a person be forgotten although events are append-only and replicated: personal fields are encrypted per person, and deleting the key forgets them everywhere (`constr~personal-data-can-be-forgotten~1`).

## Design (proposed, to be confirmed with the maintainer)

* `@PersonalData` fields are encrypted with a key per data subject, kept in a key store behind a port (ADR-131); the event payload never changes.
* Forgetting deletes the key; events, state, published views, replicas, and replays read the fields as forgotten, and every other field replays as before.
* Every copy forgets (maintainer, 2026-12-08): the reference, every subscriber, the transaction log in object storage,
  snapshots, projections, and point-in-time tables, with a record of where the data was forgotten, as an event of the
  data subject's erasure.
* Published views mask personal fields unless the reader's role is granted them; the data product description lists the classification (ADR-127).
* **Open threats of the OWASP review (maintainer, 2026-12-08):** A02; each becomes a threat with its decision in
  its assessment area, and its row in `doc/design/security_considerations.md` names the threat (ADR-167).

## Dependencies

* `save-and-load-an-aggregate-with-a-generated-repository`
* `replicate-a-replicable-schema-to-a-subscriber-database`
* `correct-an-event-by-rewinding-and-replaying`
* `describe-every-context-as-a-data-product-in-a-catalog`

## Demo Slice (Rewind Bank)

After Anna asks to be forgotten, `Account.owner` reads as forgotten in the events, the published views, `pg-replica`, and a replay, while her balances stay correct.

## Acceptance Criteria

* The scenarios of `req~forget-personal-data-in-an-append-only-log~1` pass.
* ADR-131 is `draft`, and `constr~personal-data-can-be-forgotten~1` with it.
* The demo slice's documents or generated artifacts exist and are traced.

## Tasks

- [ ] Specify the requirement and its scenarios (`@pending` first).
- [ ] Write the encryption, the key store port and its first adapter, forgetting, and masking.
- [ ] Promote ADR-131 to `draft`.
- [ ] Run the product discovery review before committing a visible change.
- [ ] Run `scripts/local-ci.sh --affected`, and Sonar in the final pre-merge check; record the acceptance evidence.

## Trace Targets

* req~forget-personal-data-in-an-append-only-log~1
* dsn~personal-data-forgotten-by-key-deletion~1
* constr~personal-data-can-be-forgotten~1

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
