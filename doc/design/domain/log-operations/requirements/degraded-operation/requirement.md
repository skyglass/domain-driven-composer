# Degraded Operation

`req~degraded-operation~1`

For every system the gateway depends on besides its own Raft peers, the product must define what keeps working, what stops,
what a client receives, and how recovery stays safe. A refused request must tell the client when to retry, append nothing, and
be safe to repeat with the same idempotency key. A single failed check must not change a mode, a correction of the wall clock
must not prolong one, and a resolver failure must not turn an endpoint of another target into an accepted destination.

Status: proposed

Covers:
- `feat~log-operations~1`

Needs: scn
