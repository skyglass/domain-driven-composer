# Compensate the Effects of a Process Update

**Milestone:** OS-3

## Goal

Let a process update also correct what running instances already did: the instance is reverted to the beginning of its
process, the effects of the steps the new version drops or changes are undone or compensated, and the new version's
steps run, including the steps it adds before the instance's position, while unchanged steps stay done and are never
compensated and sent again (maintainer, 2026-12-09: kept out of OS-1 "for simplicity").

## Design (proposed, to be confirmed with the maintainer)

* A re-run mode for processes with steps that leave the database, beside the rewind and replay of ADR-174 for internal
  histories, chosen per release: the replay compares the new
  steps with the old ones by step ID and idempotency key; an unchanged step (the e-mail confirmation) is kept and never
  compensated or resent; a step only the old version did is reverted; a changed step is reverted and runs anew; a step
  the new version adds before the instance's position runs late, with its own key.
* Reverters: a declared inverse command on an aggregate (`ReserveStock` and `ReleaseStock`), a generated reversing event
  of the target aggregate (a credit note for `Invoice`), a custom reverter where the revert needs judgement, and a
  compensating transaction for an outside effect (a refund through the payment provider), or "irreversible: keep"
  (a booked parcel); a revert the target aggregate refuses goes to the compensation or becomes a dead letter.
* The preview shows, per instance, what is kept, reverted, compensated, run late, and new; every revert and compensation
  is a step of ADR-162 and ADR-171, with keys derived from the update and the step.
* Corrections of past decisions (`correct-the-decisions-of-running-business-processes`) run on this mode.
* A new ADR records the re-run mode and its reverters; ADR-174 names it.
* **Security:** touches `accountability_compliance_and_auditability.md` (every revert and compensation is audited with
  who activated the update); no new threat.
* **A version marker for steps already outside:** a changed process records `VersionChosen(changeId)` when an instance
  reaches the change, like a branch choice (ADR-170); an instance that already took an outside effect keeps its old
  path, and new instances take the new one, so not every update needs a compensation (T3, after a workflow engine's
  patching).

## Dependencies

* `evolve-business-processes-without-breaking-running-instances`
* `run-encore-supply-a-third-demo-that-replays-its-order-process-on-a-new-version`

## Demo Slice (Encore Supply)

The update of Encore Supply's order process, re-run with compensations: the paper invoice of an invoiced order is voided
by a credit note, an order already charged is refunded and authorized again, an order already paid runs its fraud check
late, the shipped order keeps its parcel, and the e-mail confirmation goes out once.

## Acceptance Criteria

* A re-run keeps every unchanged step without compensating or resending it, reverts or compensates each dropped or
  changed step once, and runs each new step once, also when events and the activation are delivered twice.
* A refused revert goes to the compensation or becomes a dead letter; an irreversible step is kept and shown.
* A travel back in time shows each instance before and after its re-run, and every state equals a replay of its events.
* The demo slice works at its test level.

## Tasks

- [ ] Write the requirement and its scenarios, the re-run mode, the reverters and compensations, the preview, and the
      tests, with the time travel and replay tests of ADR-95.
- [ ] Write the ADR of the re-run mode and promote it to `draft`.
- [ ] Run the product discovery review before committing a visible change.
- [ ] Run `scripts/local-ci.sh --affected`, and Sonar in the final pre-merge check; record the acceptance evidence.

## Trace Targets

* dsn~process-definitions-evolve-by-replayed-upgrades~1
* the requirement of compensating a process update, written at the start of this issue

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
