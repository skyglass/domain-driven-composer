# Solution Strategy

| Goal | Approach | Decisions |
|---|---|---|
| No hand-written SQL, any database | Generate the model, repositories, and DDL at build time through the plugin's dialect | ADR-56, ADR-72, ADR-82 |
| Strict event sourcing | An append-only event table enforced by the database, state derived in the same transaction, replay and as-of queries | ADR-70, ADR-71, ADR-74, ADR-76 |
| Transparent for clients | Serve the database's protocol and forward the client's own login | ADR-57, ADR-58 |
| Replicated and tamper-evident | Journal in the configuration database, apply in commit order, chained checksums | ADR-62, ADR-64, ADR-80 |
| Scalable | Shared state only as events in the configuration database, leader-only jobs | ADR-29, ADR-47, ADR-52 |
| Self-hosting | The gateway's own state is event-sourced with the composer | ADR-77 |
