# Validate Statements at Intake

`req~intake-validation~1`

Before a transaction is acknowledged, the service must refuse every statement whose error can be known without its
data: a syntax error in a recognized statement form, an unknown table or column, a value that cannot fit its column, a
`NULL` for a `NOT NULL` column, a key repeated inside one statement or inserted twice in one transaction, and a table
outside the logged scope. Each refusal names its reason, the statement index, and the column, and never the value.
The checks must not add a database round trip for a table whose structure is known, and an outdated structure must
never refuse a valid statement. Errors that depend on the data at apply time remain for the data error policy.

Status: proposed

Covers:
- `feat~write-intake~1`

Needs: scn
