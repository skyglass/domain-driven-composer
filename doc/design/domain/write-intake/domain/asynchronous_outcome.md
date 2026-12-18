# Asynchronous Outcome

`dom~asynchronous-outcome~1`

The outcome of an asynchronous transaction as a client reads it with `SHOW GATEWAY OUTCOME`
(show-the-outcome-of-an-asynchronous-transaction): `buffered` while its schema's log is not applied up to its position,
`applied` with the row count of each statement while the apply's record of it is kept (its last 100,000
transactions), `applied` without row counts once that record is gone or when it was applied before records were kept,
and `dead letter` with its SQLSTATE and the error code its session is told, `W-SGC-97`. It never holds the
database's message, which may hold values. Its rules are the scenarios of
[asynchronous_outcome.feature](asynchronous_outcome.feature), run by `AsynchronousOutcomeDomainAcceptanceTest`.

Needs: scn
