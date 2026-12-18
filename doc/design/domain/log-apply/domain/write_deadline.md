# Write Deadline

`dom~write-deadline~1`

The Write Deadline of an asynchronous write is its acceptance time plus the duration its marker gave, both read from the
write log, so every leader decides alike (`order-buffered-writes-with-producer-sessions-and-deadlines`, A5). The
apply keeps a write whose deadline passed before the apply started as a dead letter with SQLSTATE `57014` and
`W-SGC-139`, and applies a write without a deadline or whose deadline has not passed. Its rules are the scenarios of
[write_deadline.feature](write_deadline.feature), run by `WriteDeadlineDomainAcceptanceTest`.

Needs: scn
