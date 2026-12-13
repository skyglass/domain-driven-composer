# Log Operations Glossary

The ubiquitous language of the log operations bounded context ([model](model.md)). Terms of this context; the shared kernel is in the global [Glossary](../glossary.md).

| Term | Meaning |
|------|---------|
| Target state and run outcome | Values of log apply that this context shows: `APPLIED`, `HALTED`, `DIVERGED`, and the failure category `REJECTED`. |
| Old record purger | The application use case with which the transaction log's leader deletes operational records older than the retention: inactive dead letters and completed event publications. |
| Purged records | What a purge deleted: the number of dead letters. |
| Dead letter | A journal listener that failed its last retry, kept with its attempts and last error until a later run resolves it. |
| Dead letter purge | The port that deletes the dead letters resolved before a cutoff; an open one stays. |
| Completed event purge | The port that deletes completed publications of the persisted domain events older than an age; incomplete ones are never deleted. |
| Retention of operational records | How long a resolved dead letter or a completed event publication is kept (`ddc.gateway.purge.retention`, 7 days); an open dead letter stays until its listener recovers. Records that matter only for a time have a retention of their own, such as the administrator actions (`ddc.gateway.purge.administrator-actions.retention`, 30 days, a design decision). |
| Log status | Read model with the log head and, per target, applied position, lag, oldest unapplied age, applying instance, and halted state. |
| Needs rebaseline | `NEEDS_REBASELINE`: the state of a former reference after a failover; it gets a new baseline before it applies the log again (`req~verify-a-database-at-decisive-moments~1`, a design decision). Planned. |
| Oldest unapplied age | Time since the oldest log entry a target has not applied was accepted. |
| Apply history | Newest-first read model of apply runs, halts, and skips, without SQL text or parameters. |
| Administration operation | A durable, audited resource for an administrator action that can outlive its request or initiating instance, such as rebaseline, recovery, history rebuild, or point-in-time copy. It has an immutable ID, idempotency key, status, progress, terminal outcome, and relevant position, baseline, or snapshot boundary. |
| Operation expiry | The time an administration operation is removed: a fixed period after its completion, the same for every action. |
| Job | Stored configuration of recurring work, with a kind and an optional schedule, that runs by hand or on that schedule. |
| Job execution | One run of a job or one skipped slot, with a snapshot of the configuration it ran with. Only the system creates it. |
| Service information | Read model of one service instance: the product version it runs and the API version it serves, so a client can check that it is compatible. It shows no configuration, dependency, or credential. |
| Product version | The release version of the SQL Gateway that a service instance runs, for example `0.3.0`. |
| API version | The major version of the REST API that a service instance serves, as in its path, for example `v1`. |
| Product version reader | The port through which the service information reads the product version of the running release. |
| Build info product version reader | The adapter of the product version reader that reads the build information the build writes. |
| Irreversible boundary | The documented point in an administration operation after which cancellation is refused because a durable replacement, swap, or deletion has occurred. |
| Table check | A comparison of a database's logged tables with the reference's through check entries in the log, which every database evaluates by itself at one position; its result is `MATCHED`, `DIVERGED`, or `NOT_COMPARED` (a database that could not store its result, never counted as matching). It runs after a baseline, before a planned promotion, and on demand. |
| Table repair | The repair of a subscriber's blocked table from the reference through a repair entry that only its subscription applies, followed by a check that proves it equal. |
