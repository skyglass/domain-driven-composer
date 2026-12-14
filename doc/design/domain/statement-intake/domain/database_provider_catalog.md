# Database Provider Catalog

`dom~database-provider-catalog~1`

Database Provider Catalog decides whether a gateway instance may start with the database providers it found (ADR-151):
it lists every provider that loaded, in the order it was found, and refuses the start with an error code and a
mitigation when a provider cannot be loaded (`E-DDC-47`), when two providers share a name (`E-DDC-48`), or when a
reference's address names a provider that is not installed (`E-DDC-49`). Its rules are the scenarios of
[database_provider_catalog.feature](database_provider_catalog.feature), run by
`DatabaseProviderCatalogDomainAcceptanceTest`.

Needs: scn
