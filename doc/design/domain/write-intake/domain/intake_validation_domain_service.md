# Intake Validation Domain Service

`dom~intake-validation-domain-service~1`

The Intake Validation checks the names of a write of a buffered schema against the structures of its reference
database, and refuses only what the database certainly refuses, with the database's own SQLSTATE (ADR-208): a relation
no schema of the session's search path has (`42P01`), a column its relation does not have (`42703`), a column name
several relations of the statement have and no `USING` merges (`42702`), and a function no function of its name and
number of arguments matches, defaults and `VARIADIC` counted (`42883`). It also checks what an `INSERT ... VALUES` with
a column list or an `UPDATE ... SET` assigns to each column: a value of a type its column takes neither as the same type
nor by an assignment or implicit cast of the catalog, unless the column is a string, is refused as the wrong type
(`42804`); a literal its column cannot read in any session (not a number for a number, out of an integer's range,
longer than a `varchar(n)` or `char(n)` unless the rest is spaces, not a `boolean`, `uuid`, or `json`) is refused with
the database's own SQLSTATE (`22P02`, `22003`, `22001`), and the refusal never repeats the literal. A name the catalog
could not answer for, a scope the grammar could not resolve, a search path that is not known in full, one with
temporary relations, an expression the grammar cannot type, or a literal whose reading depends on the session passes,
and the database decides. Its rules are the scenarios of
[intake_validation_domain_service.feature](intake_validation_domain_service.feature), run by
`IntakeValidationDomainServiceDomainAcceptanceTest`.

Needs: scn
