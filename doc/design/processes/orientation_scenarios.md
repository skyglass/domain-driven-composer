# Orientation Scenarios

An orientation scenario is one complete, concrete story that several [business processes](README.md) must support
together. It says what matters now, serves as an acceptance test for a whole increment, and tests the design before it
is built (ADR-30). Each is told with real names, by the people involved. **All of them describe the plan.**

## Who Appears in the Stories

These are the [personas of the end-to-end tests](../../end_to_end_testing_scenarios.md#personas).

| Persona | Actor | Client application |
|---|---|---|
| Priya | Developer of the Rewind Bank team | `bank-app` (Java, generated repositories) |
| Marco | Developer of the payments partner | `payments-feed` (sends event-sourcing messages) |
| Ben | Analyst | any SQL tool |
| Carl | Channel consumer, the statements team | `statement-worker` |
| Dana | DBA | |
| Ada | Administrator | |

## OS-1: The First Event Reaches Every Database

*Scope: coarse-grained, names systems, to-be. This is the first milestone (ADR-30), for the process `bp~build-and-run-an-event-sourced-application~1`.*

1. **Setup.** Dana prepares two PostgreSQL databases: `pg-reference` and `pg-replica`. On both she runs the setup SQL
   of the user guide:
   * the roles `bank_app` and `payments_feed`, and the subject mapping of their Keycloak clients;
   * the grants the gateway's readiness check expects.
   
   Ada declares the schema `bank` replicable (`CREATE REPLICABLE SCHEMA`), with `pg-reference` as its reference and
   `pg-replica` as its subscriber. That registration is itself an event of the gateway's configuration (ADR-77).
2. **Specify and build.** Priya's team specifies Rewind Bank in the `accounts` context:
   * the aggregates `Account` and `Transfer`;
   * the commands `OpenAccount`, `Deposit`, `Withdraw`, `TransferMoney`, and `CreditInterest`;
   * their events, with `MoneyTransferred` on channel `ledger`;
   * the rule that a balance never goes below zero, as Gherkin.
   
   The build generates the commands, the events, and `AccountBase` with its handlers (ADR-82), and Priya writes the
   rules in `Account extends AccountBase`. The composer writes the domain schema, `AccountRepository`, and the
   migration of `account_event`, `account_state`, and `account_outbox`. Priya publishes the domain schema to the
   gateway.
3. **Migrate.** The gateway runs the migration on both databases before it accepts a save.
4. **Save in three ways.**
   * Anna opens an account and deposits money, and Anna transfers 50 to Bob. `bank-app` sends the commands through
     its `CommandGateway`. The generated repository saves each change through the gateway with `bank-app`'s own
     login, in one transaction on `pg-reference`: the events at their next versions, the state rows, and the outbox.
   * `payments-feed` sends the deposits of an external payment provider as event-sourcing messages. The gateway
     translates them into the same SQL.
   * Priya's `bank-backoffice`, a plain Java application on the gateway's JDBC driver `ddc-jdbc`, the main supported
     client of OS-1, logs in over WebSocket with its Keycloak token and inserts a fee with plain SQL. PostgreSQL
     validates the token, runs the `INSERT` under the client's own role, and Dana sees the row on `pg-reference`
     with that role as its author. Ben's analyst token is refused by PostgreSQL itself, because his role may only
     read (ADR-145, ADR-152).
5. **Replicate.** Every transaction is captured into the gateway's transaction log with a checksum chained to the
   previous entry and applied to `pg-replica` in commit order. `pg-replica` computes the same checksum from its rows
   (ADR-80). Carl's `statement-worker` receives every `MoneyTransferred`.
6. **Travel back in time.** Ben reads Anna's balance with plain SQL, now and as it was before the transfer, on both
   databases. `bank-app` replays Anna's account up to yesterday evening. It resets its `account-summary` processor,
   which replays every event and rebuilds the summary.
7. **Detect a direct write.** Someone raises Bob's balance directly on `pg-replica`. The next transaction of Bob's
   account stops at `pg-replica` with the differing row shown to Ada, and `bank-app` keeps working.
8. **Correct and replay.** A deposit of 1,000 to Anna's account was recorded as 100. `bank-app` corrects it. Every
   later event (the transfer of 50 and the 10% interest) is replayed: Anna's balance becomes 1,045 instead of 55, on
   both databases. The wrong deposit and its correction stay readable with SQL.
9. **Evolve.** The bank adds a currency. Priya adds `currency` with the default `EUR` as version 2 of `MoneyDeposited`.
   The build accepts it, an older `bank-app` instance and `payments-feed` keep working, and every load sees `EUR`.

**Scope:** functional, with a measured performance baseline. Two clients, one gateway instance with pooled connections and read routing, one reference database, and one subscriber database. Every
replicated transaction is verified by its chained checksum, direct writes to the subscriber are detected, and
failures of the subscriber do not break the clients. Not in scope: promotion, several instances, load balancing, or a
replicated journal.

**What this milestone needs:** issues `001` to `025` of [the backlog](../../backlog/), with their dotted issues (for example `009.1` to `009.4`), in their order.

## OS-2: Survive an Outage of the Reference Database

*Scope: medium-grained, names systems, to-be. `bp~survive-an-outage-of-the-reference-database~1`.*

Two gateway instances serve `bank-app`. `pg-reference` stops. After the configured `promotion-time`, the leader
promotes `pg-replica`, the most advanced subscriber, and new sessions run on it; `bank-app` reconnects and keeps
saving. When `pg-reference` returns, it catches up as a subscriber.
