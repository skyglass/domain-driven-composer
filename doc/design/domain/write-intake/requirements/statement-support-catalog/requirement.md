# Statement Support Catalog

`req~statement-support-catalog~1`

A client must be able to look up, for every form of PostgreSQL SQL statement and every built-in function in the statement
inventory of the supported PostgreSQL version, whether the gateway supports it (logged, with pinned or generated values),
serves it without the log (a read, a session statement, a delegated statement, the sandbox), or refuses it, with the
reason, an example statement, and what to do instead. The gateway must behave exactly as the catalog says, and the
catalog must give such a verdict for at least 90% of the inventory; the forms without a verdict are listed by name.

Rationale:

The maintainer requires a clear guarantee of support or refusal for the full set of SQL statements, rather than the
highest possible share of supported ones (2026-11-28). A client can then plan its statements before it switches to the
gateway.

Status: proposed

Covers:
- `feat~write-intake~1`

Needs: scn
