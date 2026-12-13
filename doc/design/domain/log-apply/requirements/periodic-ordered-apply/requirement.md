# Periodic Ordered Apply

`req~periodic-ordered-apply~1`

Exactly one worker per target must apply the log to that target, at a
configured period, in position order. Consecutive batchable INSERTs may be
applied together in one PostgreSQL transaction; every other transaction must be
applied alone, after all earlier entries. A transient failure must be
retried in the next period without skipping anything.

Status: proposed

Covers:
- `feat~log-apply~1`

Needs: scn