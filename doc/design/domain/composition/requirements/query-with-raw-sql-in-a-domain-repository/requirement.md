# Query with Raw SQL in a Domain Repository

`req~query-with-raw-sql-in-a-domain-repository~1`

A client application must read with raw SQL of the database in its domain repositories: a query method declares its SQL and its parameters, and the generated implementation runs it through the gateway and maps the rows to the method's result type, also for the state as of a time.

Status: proposed

Covers:
- `feat~composition~1`

Needs: scn
