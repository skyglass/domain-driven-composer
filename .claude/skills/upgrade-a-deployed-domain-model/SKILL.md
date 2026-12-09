---
name: upgrade-a-deployed-domain-model
description: Upgrade a deployed application to a changed domain model without breaking its clients or losing an event - a changed business process drains every running instance out of the old version and replays it in the new one, in one release, without undoing what it already did; contracts between separately deployed parts (commands, events, fields, outside APIs) change by expand and contract with upcasts. Step 5 of regenerate-the-domain-model; also run alone when a deployed client (bank-app, market-app, shop-feed) changes its model.
---

# Upgrade a deployed domain model

The fifth step of `regenerate-the-domain-model`, for a model that clients or stored events already use. Input: the
classified changes of `compile-the-domain-schema`. Nothing is lost, nothing takes effect twice, and every state can still
be rebuilt by replay.

## Business process changes: drain and replay, in one release (ADR-174)

A changed process definition (a step added, changed, or deleted, a condition, a route) needs no expanding and
contracting releases (maintainer, 2026-12-09):

1. **Release** the new version inactive beside the old one; every node runs the release before the activation.
2. **Preview** per running instance: which steps are kept, superseded, skipped, and still to run.
3. **Activate** (`DefinitionActivated`): every running instance is drained out of the old version and replayed in the
   new one from its input events, without undoing what it did: a step the new version has under the same step ID is
   marked done and never sent again; a step only the old version had stays done, recorded as superseded; a step the new
   version adds before the instance's position is recorded as skipped; recorded decisions stand; from its position on,
   the new version's steps run (ADR-111, ADR-162, ADR-171). Every upgrade is audited, and an event arriving meanwhile
   waits in the instance's mailbox. Reverts and compensations are not part of an update until
   `compensate-the-effects-of-a-process-update` (OS-3).
4. **Done** when the operator view counts no instance in the old version: the old definition starts none, and its
   appliers stay, so its history still replays and travels back in time.

## Contracts between parts: expand and contract

What separately deployed parts depend on changes across two releases: a command another context must accept before the
process sends it, an event or field other clients or analysts read, an outside system's API.

1. **Expand** (release n): add the new element beside the old one - a field with a default, a new event version with its
   upcast (ADR-73), a new command. Old and new clients both work.
2. **Move**: every reader and writer moves to the new element.
3. **Contract** (release n+1, only after the move is complete): retire the old element; its applier stays, so old
   history still replays. A release that contracts before every client moved is refused at startup, with an error code
   and a mitigation.

## Prove

* A test upgrades a deployed instance while events keep arriving: nothing lost, nothing applied twice, no command sent
  again.
* A travel back in time shows each instance as it was before and after the upgrade (ADR-95).
* The demos prove it on real clients (`upgrade-both-deployed-demos-to-a-changed-domain-model`).
