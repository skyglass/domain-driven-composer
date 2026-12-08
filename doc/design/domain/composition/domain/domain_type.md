# Domain Type

`dom~domain-type~1`

The Domain Type of a domain field is the kind of value its column stores: `TEXT`, `INTEGER`, `DECIMAL(p,s)`, `BOOLEAN`,
`TIMESTAMP`, `UUID`, or `JSON`. It comes from the type the field declares, or is inferred from the field's Java type, and
it must fit that Java type. Its rules are the scenarios of [domain_type.feature](domain_type.feature), run by
`DomainTypeDomainAcceptanceTest`.

Needs: scn
