# Operations Glossary

The ubiquitous language of the operations bounded context (naming: ADR-23). Actors and shared terms are in the [global glossary](../glossary.md).

| Term | Definition |
|---|---|
| Configuration database | The gateway's own database (PostgreSQL), shared by every instance, migrated by Flyway. |
| Administrator action | A change made through the admin REST API, recorded with who made it and when. |
| Error code | The stable code of a message (`E-`, `W-`, `F-` with the module's prefix), with its mitigations. |
