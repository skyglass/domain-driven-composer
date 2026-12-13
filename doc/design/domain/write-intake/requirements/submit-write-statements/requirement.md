# Submit Write Statements

`req~submit-write-statements~5`

An authenticated client must be able to submit one SQL write statement, or several statements as one transaction, with
their parameters, through PostgreSQL's own drivers over PostgreSQL's protocol, as it would to PostgreSQL. The service must
accept a transaction to the transaction log only after the whole transaction is durably and atomically stored, identify it by
its transaction ID, the log it was appended to, its sequence in that log, and its number of statements, and must never
execute a statement in PostgreSQL on the path of the client's request: PostgreSQL runs it when the transaction log is applied.

Revision 5 (maintainer, 2026-12-09): the channel is PostgreSQL's protocol through the client's own driver, not HTTP;
revision 4 was submitted per HTTP request.

Status: proposed

Covers:
- `feat~write-intake~1`

Needs: scn