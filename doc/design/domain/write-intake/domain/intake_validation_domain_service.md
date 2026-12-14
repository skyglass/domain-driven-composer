# Intake Validation Domain Service

`dom~intake-validation-domain-service~1`

The Intake Validation checks the names of a write of a buffered schema against the structures of its reference
database, and refuses only what the database certainly refuses, with the database's own SQLSTATE (ADR-208): a relation
no schema of the session's search path has (`42P01`), a column its relation does not have (`42703`), a column name
several relations of the statement have and no `USING` merges (`42702`), and a function no function of its name and
number of arguments matches, defaults and `VARIADIC` counted (`42883`). A name the catalog could not answer for, a scope
the grammar could not resolve, a search path that is not known in full, or one with temporary relations passes, and
the database decides. Its rules are the scenarios of
[intake_validation_domain_service.feature](intake_validation_domain_service.feature), run by
`IntakeValidationDomainServiceDomainAcceptanceTest`.

Needs: scn
