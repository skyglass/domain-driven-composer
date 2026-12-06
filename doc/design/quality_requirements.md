# Quality Requirements

| Quality | Scenario | Proven by |
|---|---|---|
| Integrity | No stored event can be changed or deleted through SQL | `scn~composition.event-history-guard-refuses-to-change-a-stored-event~1` |
| Integrity | A rebuilt state equals the stored state | `scn~composition.state-rebuilder-rebuilds-the-state-by-replaying-the-events~1` |
| Integrity | A changed subscriber row is detected at the next transaction | `scn~replication.transaction-checksum-verifier-detects-a-direct-write-to-a-subscriber~1` |
| Availability | An unreachable subscriber does not delay a save | `scn~replication.transaction-checksum-verifier-catches-up-after-a-subscriber-outage~1` |
| Compatibility | An older client keeps working after a model change | `scn~composition.event-upcaster-keeps-an-older-client-working~1` |
| Transparency | A statement through the gateway answers as the database does | `scn~statement-intake.statement-forwarder-returns-the-same-result-as-the-database~1` |
