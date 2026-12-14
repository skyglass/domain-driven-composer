# Validate Statements at Intake

`req~intake-validation~1`

Before a write of a buffered schema is taken, the service must refuse every statement whose error can be known without
its data, and that the database would certainly raise: an unknown table, an unknown column, an unknown function or a
wrong number of its arguments, and an ambiguous column. Each refusal carries the database's own SQLSTATE, an error code,
the name, and a mitigation, so that a client written for the database behaves as it would there, and never a value.
Whatever the checks cannot judge passes, and the database decides. The checks must not add a database round trip for a
structure that is cached, and an outdated structure must never refuse a valid statement: a name the cache does not know
is read from the catalog before any refusal. Every statement nested deeper than a configured limit is refused before it
is parsed. A syntax error, a value that cannot fit its column, a `NULL` for a `NOT NULL` column, a key repeated inside a
statement or a transaction, and a table outside the logged scope are checked by later issues; errors that depend on
the data at apply time remain for the data error policy.

Status: draft

Covers:
- `feat~write-intake~1`

Needs: scn
