# Risks and Technical Debt

| Risk | Mitigation | Owner |
|---|---|---|
| Relaying SCRAM end to end limits what the gateway can inspect | Keep intake a transparent relay; translate only messages | `pass-postgresql-statements-through-with-the-clients-own-login` |
| Logical decoding needs a replication role and a slot that can retain WAL | Readiness checks the role; slot lag is a metric | `replicate-a-replicable-schema-to-a-subscriber-database` |
| The configuration database is a single point of failure for replication | A highly available configuration database in production that commits synchronously to a standby (`constr~configuration-database-durable-on-failover~1`) | OS-2 |
| Rebuilding the state of large aggregates takes long | Snapshots | `snapshot-long-streams` |
