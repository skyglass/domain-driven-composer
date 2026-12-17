# Own Asynchronous Writes

`dom~own-asynchronous-writes~1`

The Own Asynchronous Writes are what a client session keeps of its asynchronous transactions whose apply it has not
seen yet: for each schema of a reference, the write-log position of its last one (ADR-180,
`read-your-asynchronous-writes-in-the-same-session`). A later commit into the same schema keeps the higher position. A
statement waits only for the schemas it names, and a schema is forgotten once its applied position reached the kept
one. A statement whose wait ended at the timeout is answered by its kind: a read runs with the warning `W-SGC-120`,
and any other statement is refused with SQLSTATE `55000` and `E-SGC-121`, so it never runs before the session's
asynchronous writes. Its rules are the scenarios of [own_asynchronous_writes.feature](own_asynchronous_writes.feature),
run by `OwnAsynchronousWritesDomainAcceptanceTest`.

Needs: scn
