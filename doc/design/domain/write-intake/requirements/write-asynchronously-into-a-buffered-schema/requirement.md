# Write Asynchronously into a Buffered Schema

`req~write-asynchronously-into-a-buffered-schema~1`

A client that writes many small transactions into any schema it may write, outside a replicable one, must be able to
choose, per transaction, to be answered as soon as the transaction is durable in the gateway's write log, before
PostgreSQL applies it: the first write carries `/* sgc: async */`, or the session sets `sgc.write_mode`; otherwise the
transaction is synchronous. No statement declares a buffered schema: the gateway registers the schema itself at its
first asynchronous write, once the schema exists and the DBA granted the gateway's apply login the writes on its
tables; a missing schema and a missing grant of the apply login get the same refusal as a missing privilege, so a
client cannot tell whether the schema exists. The
answer comes once the transaction's batch is committed in the log, with 0 rows in its command tag and a notice with a
warning code and the transaction's ID; intake opens no PostgreSQL connection for it. A resend with the same idempotency
key is answered with the first answer and applied once. Only `INSERT`, `UPDATE`, `DELETE`, and `MERGE` with literals or
parameters, within the size limit and without a view, are taken asynchronously; anything else, a statement PostgreSQL
would certainly refuse, and a transaction past the schema's backlog limit are refused at once with an error code and a
mitigation, and nothing is buffered. A synchronous transaction on the same schema gets the database's own answer, as on
any other schema. The session's own order holds: a read or a synchronous statement on a schema after the session's
asynchronous transactions into it waits until they are applied, also when another gateway instance applies them, up to
`sgc.gateway.buffer.read-your-writes-timeout`; then a read is answered with a warning code and a mitigation, and a
synchronous statement is refused with an error code and a mitigation, so it never runs before them.

Status: draft

Covers:
- `feat~write-intake~1`

Needs: scn, thrt
