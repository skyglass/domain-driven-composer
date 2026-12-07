# Rewind Bank Context Map

```mermaid
flowchart LR
    feed[/"payments-feed<br/>(external system)"/]
    accounts["accounts<br/>Account, Card"]
    transfers["transfers<br/>Transfer, TransferProcess"]
    notifications["notifications<br/>customer-notifier"]
    feed -- "feed rows, translated by PaymentsFeedTranslator (anti-corruption layer)" --> accounts
    accounts -- "ledger events (published language)" --> transfers
    accounts -- "ledger events (published language)" --> notifications
    transfers -- "Withdraw, Deposit commands (application services)" --> accounts
    reporting["reporting<br/>daily-balances data product"]
    accounts -- "accounts_published views, ledger (output ports)" --> reporting
```

* **Published language:** each context's slice of the Event API (ADR-123). A published message is a thin projection of
  the internal event (ADR-125).
* **Anti-corruption layer:** `payments-feed` speaks its own format; only the translator in `accounts` knows it
  (ADR-124).
* **Own data:** each context has its own schema; no context reads another's tables (ADR-126).
* **Data products:** each context's output ports are described and listed in `ddc_catalog` (ADR-127, ADR-129);
  `reporting` builds `daily-balances` only from the published ports of `accounts` (ADR-128).
