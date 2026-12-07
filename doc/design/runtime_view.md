# Runtime View

## Save an aggregate (OS-1, steps 4 and 5)

```mermaid
sequenceDiagram
    participant App as bank-app
    participant CG as CommandGateway
    participant Repo as AccountRepository (generated)
    participant GW as Gateway (intake)
    participant Ref as pg-reference
    participant Rep as Gateway (replication)
    participant Sub as pg-replica
    App->>CG: send(TransferMoney)
    CG->>Repo: load(acc-42)
    Repo->>GW: SELECT events (own login)
    GW->>Ref: pass through
    CG->>CG: @CommandHandler, apply(MoneyTransferred)
    CG->>Repo: save(account, expected version)
    Repo->>GW: BEGIN; INSERT event; UPDATE/INSERT state; INSERT outbox; NOTIFY; COMMIT
    GW->>Ref: pass through
    Rep->>Ref: read committed transaction (logical decoding)
    Rep->>Rep: journal entry with chained checksum
    Rep->>Sub: apply rows, verify checksum, store applied position
```

## Correct an event (OS-1, step 8)

The repository appends `EventCorrected` and rewrites the state by replaying from the corrected version, in one
transaction. The correction is replicated like any transaction.
