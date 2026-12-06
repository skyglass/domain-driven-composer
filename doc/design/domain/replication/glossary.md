# Replication Glossary

The ubiquitous language of the replication bounded context (naming: ADR-23). Actors and shared terms are in the [global glossary](../glossary.md).

| Term | Definition |
|---|---|
| Journaled schema | A schema whose committed transactions the gateway records in its journal and applies to every subscriber. |
| Subscriber | A database that receives every transaction of a journaled schema in commit order and can become the reference. |
| Journal | The ordered record of the committed transactions of the journaled schemas, kept in the configuration database. |
| Chained checksum | The checksum of a transaction's canonical rows together with the checksum of the previous journal entry, so that a lost, reordered, or changed transaction changes every later checksum. |
| Applied position | The last journal position a subscriber applied, stored in the subscriber in the same transaction. |
| Promotion | Making a subscriber the reference after the reference has been unreachable for the configured time. |
