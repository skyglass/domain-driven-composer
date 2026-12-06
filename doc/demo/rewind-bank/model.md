# Rewind Bank Model

The composer generates the command and event records and the abstract `<Aggregate>Base` classes from these tables
(ADR-82); the bank's developers write only the rules in `Account extends AccountBase` and
`Transfer extends TransferBase`.

## Aggregates

| Aggregate | Identity | Fields | Point in time |
|---|---|---|---|
| `Account` | `accountId` | `owner TEXT`, `balance DECIMAL(12,2)`, `overdraftLimit DECIMAL(12,2)`, `needsDecision BOOLEAN` | daily |
| `Transfer` | `transferId` | `fromAccount -> Account (from)`, `toAccount -> Account (to)`, `amount DECIMAL(12,2)`, `status TEXT` | |

## Commands

| Command | Aggregate | Fields | Records | Rule |
|---|---|---|---|---|
| `OpenAccount` | `Account` (creates) | `accountId`, `owner` | `AccountOpened` | |
| `Deposit` | `Account` | `accountId`, `amount` | `MoneyDeposited` | `account-refuses-a-non-positive-amount` |
| `Withdraw` | `Account` | `accountId`, `amount` | `MoneyWithdrawn` | `account-never-goes-below-zero` |
| `CreditInterest` | `Account` | `accountId`, `ratePercent` | `InterestCredited` | `account-credits-interest-on-its-current-balance` |
| `ApproveOverdraft` | `Account` | `accountId`, `limit` | `OverdraftApproved` | |
| `ReverseWithdrawal` | `Account` | `accountId`, `withdrawalVersion` | `WithdrawalReversed` | |
| `TransferMoney` | `Transfer` (creates) | `transferId`, `fromAccount`, `toAccount`, `amount` | `TransferRequested` | `transfer-refuses-the-same-source-and-target` |
| `CompleteTransfer` | `Transfer` | `transferId` | `TransferCompleted` | `transfer-completes-after-debit-and-credit` |
| `FailTransfer` | `Transfer` | `transferId`, `reason` | `TransferFailed` | `transfer-undoes-the-debit-when-the-credit-fails` |

## Events

| Event | Version | Channels |
|---|---|---|
| `AccountOpened` | 1 | `ledger` |
| `MoneyDeposited` | 1, 2 (adds `currency`; upcaster defaults to `EUR`) | `ledger` |
| `MoneyWithdrawn` | 1, 2 (adds `currency`) | `ledger` |
| `InterestCredited` | 1 | `ledger` |
| `OverdraftApproved`, `WithdrawalReversed` | 1 | `ledger` |
| `TransferRequested`, `TransferCompleted`, `TransferFailed` | 1 | `transfers` |

## Processes and processors

| Name | Kind | Reacts to | Does |
|---|---|---|---|
| `TransferProcess` | process manager (`@ProcessManager`, by `transferId`, ADR-101) | `TransferRequested` (starts), `MoneyWithdrawn`, `MoneyDeposited`, `TransferCompleted` or `TransferFailed` (ends) | withdraws, deposits, completes or fails the transfer |
| `customer-notifier` | event processor, `@SkipOnReplay` (ADR-102) | `ledger` | notifies the customer of each movement, never twice |
| `account-summary` | event processor, segmented (ADR-87) | `ledger` | keeps a per-customer summary table, resettable and replayable |
| `statement-worker` | channel consumer | `ledger` | writes statements; failures become dead letters |

Dead letters, corrections (`EventCorrected`), and replay come from the product (`ddc-model`), not from the bank.
