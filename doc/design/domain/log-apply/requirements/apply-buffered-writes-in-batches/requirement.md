# Apply Buffered Writes in Batches

`req~apply-buffered-writes-in-batches~2`

The asynchronous transactions of a buffered schema must reach PostgreSQL in the order of the schema's write log, many in
one database transaction, so that PostgreSQL carries one commit per batch and not per client transaction, with the
applied position in the same transaction, so that a crash or a new leader applies each transaction once. Each
transaction is applied with the `search_path` its session had at intake, by the gateway's own apply login, which acts
for no one. A transaction that fails is rolled back alone and kept with its error as a dead letter, while the rest of
its batch is applied; a transient error retries the batch and dead-letters nothing.

A schema stays registered as buffered while the apply login may use it. Once the DBA dropped it, or the apply login
lost `USAGE` on it, and its log holds no unapplied transaction, the leader ends its registration with an audit row and
a warning, so it is no longer listed; its unapplied transactions become dead letters first, so nothing is lost
silently. A refusal on one table ends nothing. A later asynchronous write registers the schema again, and its log
continues where it stopped.

Status: draft

Covers:
- `feat~log-apply~1`

Needs: scn, dsn
