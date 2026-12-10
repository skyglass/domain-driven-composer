# Risks and Technical Debt

| Risk | Mitigation | Owner |
|---|---|---|
| Relaying SCRAM end to end limits what the gateway can inspect | Keep intake a transparent relay; translate only messages | `pass-postgresql-statements-through-with-the-clients-own-login` |
| Logical decoding needs a replication role and a slot that can retain WAL | Readiness checks the role; slot lag is a metric | `replicate-a-replicable-schema-to-a-subscriber-database` |
| The configuration database is a single point of failure for replication | A highly available configuration database in production that commits synchronously to a standby (`constr~configuration-database-durable-on-failover~1`) | OS-2 |
| Rebuilding the state of large aggregates takes long | Snapshots | `snapshot-long-streams` |
| Quality goal 1: bulk ingestion through JSON on WebSocket may miss 1,000,000 rows in 60 s | Measure first; a binary row encoding and `COPY` for batches | `define-and-prove-the-products-quality-goals-on-load-profiles`, `benchmark-ddc-jdbc-against-postgresqls-driver-with-rewind-bank-data` |
| Quality goal 3: the gateway's latency overhead on WebSocket is not measured | Measure against direct connections; Traefik in TCP passthrough | `measure-the-gateways-throughput-against-direct-connections` |
| Quality goal 5: synchronous writes depend in series on the database, Keycloak, Traefik, and object storage, below 99.99% together | One availability objective per write mode; buffered writes ride through a database outage (ADR-149) | `define-and-prove-the-products-quality-goals-on-load-profiles` |
| Quality goal 6: an asynchronous standby can lose an acknowledged synchronous commit at failover | Check and report `synchronous_commit` and the standby mode; a synchronous standby on the production-like profile | `measure-the-postgresql-settings-os-1-depends-on-and-guide-the-dba` |
| Quality goal 7: a managed database instance fails over in 60 to 120 s, above the 30 s goal | A recovery objective per write mode; a database cluster profile | `define-and-prove-the-products-quality-goals-on-load-profiles` |
| Quality goal 8: subscribers that poll object storage lag more than 1 s | Writers notify subscribers (ADR-191) | `define-and-prove-the-products-quality-goals-on-load-profiles` |
| Quality goal 15: SeaweedFS's support of conditional creates is unverified | Prove it in the storage contract test of ADR-155 | `keep-each-aggregates-event-history-in-s3-compatible-object-storage` |
| Quality goal 17: the proprietary transaction log keeps every batch until the Iceberg tier exists | The Iceberg tier and its maintenance; compact small recent objects | `keep-the-transaction-log-in-iceberg-format` |
| Quality goal 18: connections grow with distinct roles and open transactions, since each client logs in as itself | Pools per role with transaction-level sharing; the database's limits per role | `serve-many-sessions-with-few-database-connections` |
| Benchmarks on shared CI runners vary more than a 5% regression gate | Gate on the ratio to a direct-connection run of the same job, repeated, by median and spread | `define-and-prove-the-products-quality-goals-on-load-profiles` |
