# Producer Contract

`req~producer-contract~3`

The service must tell producers exactly what an acknowledgement means: the
transaction is durably stored and will be applied to every target exactly
once, but it has not been executed yet. It must state the order it
guarantees: transactions with the same partition value, and all
transactions in the global log, are applied in acknowledgement order; two
partitioned transactions in different partition buckets are not ordered
against each other, even from the same producer, unless they are submitted
as one transaction, their tables share a co-partition mapping, or the later
one names the earlier one as the transaction it must be applied after. An acknowledgement must
never contain affected row counts, result sets, generated keys, or
constraint errors, because none of them exist at submission time. The
global position of a transaction must be available later, through the log
status of the administrator API, which must report the expected delay until a transaction is visible in a target. A
`SELECT` statement takes the route `DELEGATE` and runs on PostgreSQL, and is never appended, because the transaction log only accepts writes. A client
submits through its driver over PostgreSQL's protocol, and the options the protocol has no field for travel as
comment markers, `/* ddc: <option> */`: a submission that carries an idempotency key must, when repeated with
the same key, return the original acknowledgement and must not be appended again, so a client can retry safely after a
lost connection or a server error; a submission without one is appended each time it is submitted.

Revision 3 (maintainer, 2026-12-09): reads run on PostgreSQL instead of being refused, and the idempotency key and the
transaction to be applied after are optional markers in the statement instead of HTTP headers.

Status: proposed

Covers:
- `feat~write-intake~1`

Needs: scn
