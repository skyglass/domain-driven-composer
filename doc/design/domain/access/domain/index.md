# Access Domain Classes

The domain classes of access that hold business rules, each specified by a `dom` item with one scenario per rule
(ADR-41), run by `DomainClassCucumberTest`.

| Domain class | Item | Scenarios |
|---|---|---|
| [Token Login](token_login.md) | `dom~token-login~1` | [token_login.feature](token_login.feature) |
| [Client Admission](client_admission.md) | `dom~client-admission~1` | [client_admission.feature](client_admission.feature) |
| [Repeated Refusals](repeated_refusals.md) | `dom~repeated-refusals~1` | [repeated_refusals.feature](repeated_refusals.feature) |
| [Grant Snapshot](grant_snapshot.md) | `dom~grant-snapshot~1` | [grant_snapshot.feature](grant_snapshot.feature) |
| [Fresh Grant Reads](fresh_grant_reads.md) | `dom~fresh-grant-reads~1` | [fresh_grant_reads.feature](fresh_grant_reads.feature) |
