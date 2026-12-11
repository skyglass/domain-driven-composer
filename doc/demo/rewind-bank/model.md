# Rewind Bank Model

The composer generates the command and event records and the abstract `<Aggregate>Base` classes from these tables
(ADR-82); the bank's developers write only the rules in `Account extends AccountBase` and
`Transfer extends TransferBase`.

## Bounded Contexts

Each context owns its schema, publishes its slice of the Event API, and reaches the others only through their events or
application services (`constr~contexts-work-as-microservices~1`, ADR-126). See the [context map](context_map.md).
Each context offers its data as a data product with declared ports (ADR-127), listed in the catalog `ddc_catalog`
(ADR-129). Analysts read the `<context>_published` views (ADR-128), never the internal tables. `Account.owner` is
personal data (`@PersonalData`, ADR-131, forgotten in OS-2 by `forget-personal-data-in-an-append-only-log`), and `MoneyDeposited` carries its business time (`@EventTime`, ADR-130).

| Context | Aggregates, processes, processors | Schema | Publishes | Reacts to |
|---|---|---|---|---|
| `accounts` | `Account` (with `Card`), `account-summary`, `statement-worker`, `FraudWatch`, `PaymentsFeedTranslator` | `accounts` | `ledger`, `cards` | `payments-feed` rows (translated, ADR-124), the commands of `TransferProcess` |
| `transfers` | `Transfer`, `TransferProcess` | `transfers` | `transfers` | `ledger` (`MoneyWithdrawn`, `MoneyDeposited`) |
| `notifications` | `customer-notifier` | `notifications` | none | `ledger` |
| `reporting` | `daily-balances` (a consumer-aligned data product) | `reporting` | `reporting_published.daily_balances` | `accounts_published` views and `ledger` only |

`payments-feed` is an external system: its rows enter `accounts` only through `PaymentsFeedTranslator`, which turns each
row into a `Deposit` command keyed by the feed's message ID (ADR-124, ADR-117).

## Aggregates

| Aggregate | Identity | Fields | Point in time |
|---|---|---|---|
| `Account` | `accountId` | `owner TEXT`, `balance DECIMAL(12,2)`, `overdraftLimit DECIMAL(12,2)`, `needsDecision BOOLEAN` | daily |
| `Card` (entity of `Account`, `@AggregateMember`) | `cardId` (`@EntityId`) | `status TEXT`, `dailyLimit DECIMAL(12,2)` | |
| `Transfer` | `transferId` | `fromAccount -> Account (from)`, `toAccount -> Account (to)`, `amount DECIMAL(12,2)`, `status TEXT` | |

## Commands

| Command | Aggregate | Fields | Records | Rule |
|---|---|---|---|---|
| `OpenAccount` | `Account` (creates) | `accountId`, `owner` | `AccountOpened` | |
| `Deposit` | `Account` | `accountId`, `amount` | `MoneyDeposited` | `account-refuses-a-non-positive-amount` |
| `Withdraw` | `Account` | `accountId`, `amount` | `MoneyWithdrawn`, `FeeCharged` | `account-never-goes-below-zero` |
| `CreditInterest` | `Account` | `accountId`, `ratePercent` | `InterestCredited` | `account-credits-interest-on-its-current-balance` |
| `ApproveOverdraft` | `Account` | `accountId`, `limit` | `OverdraftApproved` | |
| `ReverseWithdrawal` | `Account` | `accountId`, `withdrawalVersion` | `WithdrawalReversed` | |
| `IssueCard` | `Account` (entity `Card`) | `accountId`, `cardId`, `dailyLimit` | `CardIssued` | |
| `BlockCard` | `Account` (entity `Card`) | `accountId`, `cardId` | `CardBlocked` | |
| `TransferMoney` | `Transfer` (creates) | `transferId`, `fromAccount`, `toAccount`, `amount` | `TransferRequested` | `transfer-refuses-the-same-source-and-target` |
| `CompleteTransfer` | `Transfer` | `transferId` | `TransferCompleted` | `transfer-completes-after-debit-and-credit` |
| `FailTransfer` | `Transfer` | `transferId`, `reason` | `TransferFailed` | `transfer-undoes-the-debit-when-the-credit-fails` |

## Events

| Event | Version | Channels |
|---|---|---|
| `AccountOpened` | 1 | `ledger` |
| `MoneyDeposited` | 1, 2 (adds `currency`; upcaster defaults to `EUR`) | `ledger` |
| `MoneyWithdrawn` | 1, 2 (adds `currency`) | `ledger` |
| `FeeCharged` | 1 | `ledger` |
| `InterestCredited` | 1 | `ledger` |
| `OverdraftApproved`, `WithdrawalReversed` | 1 | `ledger` |
| `CardIssued`, `CardBlocked` | 1 | `cards` |
| `TransferRequested`, `TransferCompleted`, `TransferFailed` | 1 | `transfers` |

## Processes and processors

| Name | Kind | Reacts to | Does |
|---|---|---|---|
| `TransferProcess` | process manager (`@ProcessManager`, by `transferId`, ADR-101) | `TransferRequested` (starts), `MoneyWithdrawn`, `MoneyDeposited`, `TransferCompleted` or `TransferFailed` (ends) | withdraws, deposits, completes or fails the transfer |
| `customer-notifier` | event processor, `@SkipOnReplay` (ADR-102) | `ledger` | notifies the customer of each movement, never twice |
| `account-summary` | event processor, consumer group `summaries` (ADR-103) | `ledger` | keeps a per-customer summary table, resettable and replayable |
| `statement-worker` | channel consumer, consumer group `statements` | `ledger` | writes statements; failures become dead letters |

Dead letters, corrections (`EventCorrected`), deadlines, and replay come from the product (`ddc-model`), not from the bank.

## Actors

Every `Account` and every `Transfer` (with its `TransferProcess`) runs as an actor on the node that owns its segment
(ADR-111). The bank's code does not change for it: the same `@Aggregate` class, hosted by `ddc-client`.

| Actor | Mailbox | Passivated after | Deadlines | On failure |
|---|---|---|---|---|
| `Account` | 1,000 | 10 minutes | `month-end-interest`, the 1st at 00:00 (`@DeadlineHandler`) | 3 restarts with backoff, then a dead letter (ADR-113) |
| `Transfer` and `TransferProcess` | 100 | when completed or failed | `transfer-timeout`, 10 minutes | the same |

* **One writer per account.** Commands of `acc-42` queue in its mailbox and run one at a time on its node, so the
  bank sees no stale-version retries; the expected version still fences an old owner after a rebalance.
* **Messages.** `TransferProcess` sends `Withdraw` and `Deposit` to the account actors through its outbox, at least
  once, and each account applies a message ID once (ADR-114). `CommandGateway.send` tells; `sendAndWait` asks with a
  timeout.
* **Deadlines.** Each account schedules its own month-end interest as an event; a transfer schedules its timeout and
  cancels it on completion (ADR-112). No cron job scans all accounts.
* **Backpressure.** A full mailbox refuses at once with `W-CLI-1` instead of slowing everyone down.

## Who does what

| Part | Responsibility |
|---|---|
| Gateway | persistence: every save through it; coordination: registers the bank's nodes, assigns segments with epochs, fences stale nodes (ADR-120); replication: its own journal reader and one applier per subscriber, as actors (ADR-121) |
| `bank-app` nodes | host the actors (`Account`, `Transfer`, `TransferProcess`, `FraudWatch`) and the consumer groups; produce their events through the gateway; handle events once |
| Bank developers | write the rules in the aggregate and actor classes with the product's annotations; no coordination, retry, or SQL code |

`FraudWatch` is an event-sourced actor that is not an aggregate (`@EventSourcedActor(name = "fraud-watch", key = "customerId")`,
`@ActorSettings(mailboxCapacity = 100)`). It receives `MoneyWithdrawn` through an `@ActorMessageHandler` and, after three
withdrawals within a minute, records `SuspiciousActivityDetected` and sends `BlockCard`. No third-party actor or
event-sourcing framework is used (ADR-119).

## Reliability of every consumer group

No bank event stays unprocessed (ADR-115 to ADR-118). Each consumer group has a retry policy and a dead-letter
channel:

| Group | Attempts | Backoff | Not retried | Dead-letter channel | Effect |
|---|---|---|---|---|---|
| `transfers` | 10 | 100 ms to 30 s | `E-DEMO-1` (overdraw) | `transfers.dead` | database |
| `statements` | 5 | 1 s to 1 min | | `statements.dead` | database |
| `summaries` | 5 | 1 s to 1 min | | `summaries.dead` | database |
| `notifications` | 3 | 10 s to 10 min | address unknown | `notifications.dead` | outside, with an idempotency key |

* **Order.** A dead letter of `acc-42` holds back the later events of `acc-42` for that group only; other accounts
  and other groups go on.
* **Decisions.** An administrator retries, skips with a reason, or routes a dead letter to another handler, as often
  as needed; each decision has an ID and is applied once. `notifications` also retries its dead letters
  automatically after an hour.
* **Once.** Delivery is at least once. Database effects commit with their processed mark; `customer-notifier` passes
  its idempotency key to the mail service; `bank-app`, `payments-feed`, and the JDBC driver resend with the same key.
* **Nothing left behind.** Reconciliation counts every event of every group as handled, skipped, or dead-lettered;
  health shows lag, dead letters, and unaccounted events per group. A standby `bank-app` node takes over the claims of
  a failed one.

Settings: `ddc.consumer-groups.<group>.retry.max-attempts`, `.retry.backoff`, `.retry.retryable`,
`.dead-letter.channel`, `.dead-letter.auto-retry-after`, and `.lag-limit`.

## Error codes

Every refusal of the bank has a code of `ddc-errors` and a mitigation (ADR-48); the domain scenarios name the codes.

| Code | Refusal | Mitigation |
|---|---|---|
| `E-DEMO-1` | A withdrawal or transfer would take the balance below zero. | Withdraw at most the balance, or deposit first. |
| `E-DEMO-2` | A deposit, withdrawal, or transfer has an amount of zero or less. | Give an amount greater than zero. |
| `E-DEMO-3` | A transfer has the same account as its source and its target. | Choose two different accounts. |
| `E-DEMO-4` | A withdrawal uses a blocked card. | Unblock the card, or use another card of the account. |

## Read model and snapshots

| Table or view | Kind | Serves |
|---|---|---|
| `account_current`, `transfer_current` | current, one row per root | `bank-app` reads by identity |
| `account_card_current` | current, one row per card | card checks |
| `account_state`, `account_card_state`, `transfer_state` | history with `valid` | as-of questions |
| `account_money_deposited`, `account_money_withdrawn`, ... | typed event views | reports in CloudBeaver |
| `account_pit` | point in time, daily | month-end balances |
| `account_snapshot` | snapshots every 100 events and daily, revision `1` | recovering actors, rewind, correction |

`Account` is annotated `@Aggregate(snapshotEvery = 100)` with `@SnapshotRevision("1")`; `ddc.snapshots.account.at-points=daily`
adds a snapshot at the end of each day, so a rewind to any time starts at most a day before it.

## Nodes and configuration

| Setting | Rewind Bank's value | Meaning |
|---|---|---|
| `replicas` of `bank-app` (Compose) | 3 | the number of nodes; change it freely |
| `ddc.consumer-groups.<group>.segments` | see the README | fixed per group; the most nodes that can share the group |
| `ddc.consumer-groups.<group>.threads` | 2 | threads per node for the group's claimed segments |
| `ddc.commands.segments` | 64 | command segments for routing by account (ADR-106) |
| `spring.datasource.url` | `jdbc:ddc://gw-1:8765/bank?login=token` | the gateway through the product's JDBC driver; from OS-2 it lists several |
