# Known Transaction

`dom~known-transaction~1`

The instance group remembers each of the last 100,000 asynchronous transactions of all schemas, with or without an
idempotency key: its reference, schema, position, transaction ID, key, and the role that wrote it
(show-the-outcome-of-an-asynchronous-transaction). A client may see a transaction only in a schema its role may use: by
its transaction ID, which is unguessable, whichever role asks, and by its key only when the client's role wrote it,
since keys can be guessed and a key must never reveal another client's transaction
(`thrt~a-reused-idempotency-key-reveals-another-transaction~1`). A transaction logged before roles were kept is found
by its ID only. Its rules are the scenarios of [known_transaction.feature](known_transaction.feature), run by
`KnownTransactionDomainAcceptanceTest`.

Needs: scn
