---
name: upgrade-a-deployed-domain-model
description: Upgrade a deployed application to a changed domain model without breaking its clients or losing an event - expand and contract across releases, upcasts for changed events, and rewind and replay of every running process instance on the new business process version, with reverters and compensating transactions where effects change. Step 5 of regenerate-the-domain-model; also run alone when a deployed client (bank-app, market-app, shop-feed) changes its model.
---

# Upgrade a deployed domain model

The fifth step of `regenerate-the-domain-model`, for a model that clients or stored events already use. Input: the
classified changes of `compile-the-domain-schema`. Nothing is lost, nothing takes effect twice, and every state can still
be rebuilt by replay.

## Expand and contract

1. **Expand** (release n): add the new element beside the old one - a field with a default, a new event version with its
   upcast (ADR-73), a new command, a second association key, a new process step. Old and new clients both work.
2. **Move**: every reader and writer moves to the new element; the upgrade of process instances below runs.
3. **Contract** (release n+1, only after the move is complete): retire the old element. A retired step or event keeps its
   applier, so old history still replays and travels back in time.

A release whose contract needs instances or clients that have not moved yet is refused at startup, with an error code and
a mitigation.

## Rewind and replay business processes (ADR-174)

When a process definition changes:

* **Plain upgrade** when no effect can change: each running instance is replayed in the new version and records
  `ProcessUpgraded`.
* **Re-run** otherwise: each running instance is rewound to before its first step, its input events are replayed in the
  new version, and the new steps are compared with the old ones: unchanged steps are kept by their idempotency key and
  not sent again; steps only the old version did are reverted by an inverse command, a reversing event, or a custom
  reverter; outside effects get their compensating transaction; steps only the new version does run once.
* A preview shows, per instance, what is kept, reverted, compensated, and new, before `DefinitionActivated`; every re-run
  is audited, and an event arriving meanwhile waits in the instance's mailbox (ADR-111, ADR-162, ADR-171).

## Prove

* A test upgrades a deployed instance while events keep arriving: nothing lost, nothing applied twice, no command sent
  again.
* A travel back in time shows each instance as it was before and after the upgrade (ADR-95).
* The demos prove it on real clients (`upgrade-both-deployed-demos-to-a-changed-domain-model`).
