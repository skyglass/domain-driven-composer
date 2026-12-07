# Host the Gateway's Own Lifecycles as Actors

`req~host-the-gateways-own-lifecycles-as-actors~1`

The gateway must run its own lifecycles as event-sourced actors on the product's actor host, the way a client application does: one journal reader per reference database, one applier per subscriber, one configuration applier per instance, and one process per promotion, each recovered from its events after a restart, readable as of any time, supervised, and placed on one gateway instance at a time.

Status: proposed

Covers:
- `feat~operations~1`

Needs: scn
