# Fresh Grant Reads

`dom~fresh-grant-reads~1`

Fresh Grant Reads bounds the catalog reads that decide a refused asynchronous write again (ADR-146,
`confirm-a-grant-refusal-by-a-fresh-catalog-read`): a schema of a reference is read at most once per
`sgc.gateway.authorization.snapshot-min-interval` (1 s by default), so a client that keeps sending writes its role may
not make cannot load the catalog. Each schema is bounded alone, and the bound holds per instance: a group of N instances
reads a schema at most N times per interval. A schema whose last read is older than the interval is forgotten when many
schemas are counted. Its rules are the scenarios of [fresh_grant_reads.feature](fresh_grant_reads.feature), run by
`FreshGrantReadsDomainAcceptanceTest`.

Needs: scn
