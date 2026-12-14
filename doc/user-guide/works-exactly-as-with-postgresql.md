# Works Exactly as with PostgreSQL

Through the gateway, a client gets what it gets from its PostgreSQL database directly: every statement goes to the
database unchanged, with the client's own login, and every answer, error, and transaction comes back unchanged. The
only differences are the routes the gateway does not serve yet, which it refuses as database errors (SQLSTATE `0A000`,
`E-DDC-20`, `E-DDC-21`, or `E-DDC-28`), and the connection rules of [Connecting through the gateway](README.md#connecting-through-the-gateway).

`StatementRoundTripIT` proves this list: it runs the same corpus of statements directly and through the gateway with
each driver and compares the answers, and it runs the driver features below.

## Statements

| Kind | Example | Through the gateway |
|---|---|---|
| Reads with every column type | `SELECT 1::int, 'a'::text, now()::date, 1.5::numeric, true, NULL` | the same rows and types |
| Writes | `INSERT`, `UPDATE`, `DELETE` | the same counts |
| Transactions | `BEGIN`, `COMMIT`, `ROLLBACK`, savepoints | the same outcome |
| Session settings | `SET search_path`, `SET TIME ZONE`, `SHOW` | the same; the gateway routes by the new search path |
| Structure changes | `CREATE TABLE`, `ALTER TABLE`, `DROP TABLE` | the same, decided by the database's grants |
| Roles and grants | `CREATE ROLE`, `GRANT`, a statement the role may not run | the same, decided by the database's grants |
| Errors | a syntax error, a missing table, a division by zero | the same SQLSTATE and message |
| Who runs it | `SELECT current_user` | the client's own role |

## Drivers

| Feature | JDBC | psycopg | pgx | `psql` |
|---|---|---|---|---|
| Login with SCRAM and `verify-full` | yes | yes | yes | yes |
| SCRAM's channel binding | only where the gateway presents the database's own certificate; by default `channel_binding=disable` ([Choosing the certificate](README.md#choosing-the-certificate)) | same | same | same |
| Simple and prepared statements | yes | yes | yes | yes |
| Batches and pipelines | yes | yes | yes | `\startpipeline` |
| `COPY ... FROM STDIN` | yes | yes | yes | yes |
| Cancel a running statement | yes | yes | yes | yes |
