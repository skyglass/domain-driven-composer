# Write Asynchronously into a Buffered Schema

`req~write-asynchronously-into-a-buffered-schema~1`

A client that writes many small transactions into a buffered schema must be able to choose, per transaction, to be
answered as soon as the transaction is durable in the gateway's write log, before PostgreSQL applies it: the first
write carries `/* ddc: async */`, or the session sets `ddc.write_mode`, or the schema's default write mode applies. The
answer comes once the transaction's batch is committed in the log, with 0 rows in its command tag and a notice with a
warning code and the transaction's ID; intake opens no PostgreSQL connection for it. A resend with the same idempotency
key is answered with the first answer and applied once. Only `INSERT`, `UPDATE`, `DELETE`, and `MERGE` with literals or
parameters, within the size limit and without a view, are taken asynchronously; anything else, a statement PostgreSQL
would certainly refuse, and a transaction past the schema's backlog limit are refused at once with an error code and a
mitigation, and nothing is buffered. A synchronous transaction on the same schema gets the database's own answer, as on
any other schema.

Status: draft

Covers:
- `feat~write-intake~1`

Needs: scn
