# Durable Ordered Transaction Log

`req~durable-ordered-transaction-log~2`

Every accepted transaction must be appended to a durable log together with
its SQL text, typed parameters, and the session context that affects its
result. Log positions must be gap-free, strictly increasing, and assigned in
one order across all service instances. An append must be acknowledged only
after it is durably written, and the write path must not include a database
round trip, so that the transaction log accepts writes faster than the database it
feeds. Acknowledged entries must survive a restart of every instance, and a
corrupted entry must be detected before anything is applied from it.

Status: proposed

Covers:
- `feat~transaction-log~1`

Needs: scn
