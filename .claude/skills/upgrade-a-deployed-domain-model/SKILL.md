---
name: upgrade-a-deployed-domain-model
description: Upgrade a deployed application to a changed domain model without breaking its clients or losing an event - a changed business process moves every running instance back to its nearest checkpoint and replays it in the new version, in one release, with a clean history; contracts between separately deployed parts (commands, events, fields, outside APIs) change by expand and contract with upcasts. Step 5 of regenerate-the-domain-model; also run alone when a deployed client (bank-app, market-app, shop-feed) changes its model.
---

# Upgrade a deployed domain model

The fifth step of `regenerate-the-domain-model`, for a model that clients or stored events already use. Input: the
classified changes of `compile-the-domain-schema`. Nothing is lost, nothing takes effect twice, and every state can still
be rebuilt by replay.

## Business process changes: rewind to a checkpoint and replay, in one release (ADR-174)

A changed process definition (a step added, changed, or deleted, a condition, a route) needs no expanding and
contracting releases (maintainer, 2026-12-09):

1. **Release** the new version inactive beside the old one; every node runs the release before the activation.
2. **Preview** per running instance: its history, the checkpoint it moves back to, and the steps the new version
   replays.
3. **Activate** (`DefinitionActivated`): for every running instance, `ProcessRewound` is appended with the
   activation's transaction time, naming its nearest state checkpoint (ADR-110) before the old version's first step: a
   bitemporal correction (ADR-74), so the old version's events after it are no longer current from then on, and stay
   in the log unchanged. The input events after it are appended again with their original valid time and a link to the
   original, and the new version's steps append theirs (`ProcessReplayed`, ADR-111, ADR-162, ADR-171): as of now the
   history is the one the new version would have written, and `replay(id, asRecordedAt)` still shows the old one.
   Every upgrade is audited, and an event arriving meanwhile waits in the instance's mailbox. This holds for steps that stay in the application's own event history; a step whose
   effect leaves the database (a payment, an e-mail) is undone by a compensation (ADR-175), and a version change of such
   a process is `compensate-the-effects-of-a-process-update` (OS-3).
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

## Agents

* **Agents only with permission (maintainer, 2026-12-13):** never start a subagent or parallel agents on your own; ask the maintainer each time and start one only after an explicit yes. Do the work yourself otherwise.
