# Assumptions

| Assumption | Confirmed by |
|---|---|
| PostgreSQL 18 accepts SASL OAUTHBEARER relayed by a gateway with a validator that trusts the gateway's verdict | `log-in-with-an-openid-token-through-the-postgresql-protocol` |
| `pgoutput` gives every row of a journaled transaction in commit order with enough detail for a canonical checksum | `replicate-a-journaled-schema-to-a-subscriber-database` |
| A range-partitioned table can carry the primary key `(stream_id, version)` when `recorded_at` is part of it, or needs a separate uniqueness table | `generate-the-event-state-and-outbox-tables-in-the-dialect-of-a-plugin` |
