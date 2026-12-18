# Unchanged Write

`dom~unchanged-write~1`

The Unchanged Write decides that an asynchronous transaction applied at the apply is a signal of a lost update
(record-asynchronous-writes-that-changed-no-row): when at least one of its statements changed no row, for example an
`UPDATE` guarded by a version that another write changed first, or an `INSERT ... ON CONFLICT DO NOTHING` that
inserted nothing. A transaction whose every statement changed a row is not one, and neither is a dead letter, which is
told by its own warning. The client was answered before the apply, so the signal is never a refusal: it is the warning
`W-SGC-132`, which names the transaction, its idempotency key, its schema, and the numbers of its statements that
changed no row, never their values. Its rules are the scenarios of [unchanged_write.feature](unchanged_write.feature),
run by `UnchangedWriteDomainAcceptanceTest`.

Needs: scn
