# Rewind Bank Event-Storming Timeline

Derived from the scenarios of `doc/demo/rewind-bank/requirements/` (ADR-122, `reconcile-domain-model`, "Event Storming
from scenarios"). Read left to right in time; a pivotal event or a change of persona marks a context boundary.

| # | Actor | Command | Aggregate | Event | Policy | Read model | External system | Context |
|---|---|---|---|---|---|---|---|---|
| 1 | Customer | `OpenAccount` | `Account` | `AccountOpened` | | `account_current` | | `accounts` |
| 2 | `payments-feed` | `Deposit` | `Account` | `MoneyDeposited` | | `account_current`, statements | `payments-feed` (via `PaymentsFeedTranslator`) | `accounts` |
| 3 | Customer | `IssueCard` | `Account` (`Card`) | `CardIssued` | | `card_current` | | `accounts` |
| 4 | Customer | `TransferMoney` | `Transfer` | `TransferRequested` (pivotal) | `TransferProcess` starts | | | `transfers` |
| 5 | `TransferProcess` | `Withdraw` | `Account` | `MoneyWithdrawn`, `FeeCharged` | `TransferProcess` continues | | | `accounts` |
| 6 | `TransferProcess` | `Deposit` | `Account` | `MoneyDeposited` | `TransferProcess` continues | | | `accounts` |
| 7 | `TransferProcess` | `CompleteTransfer` or `FailTransfer` | `Transfer` | `TransferCompleted` or `TransferFailed` | `TransferProcess` ends | transfer history | | `transfers` |
| 8 | (deadline) | `CreditInterest` | `Account` | `InterestCredited` | month-end deadline (ADR-112) | | | `accounts` |
| 9 | (any ledger event) | | | | `customer-notifier`, `@SkipOnReplay` | | mail service | `notifications` |
| 10 | (any ledger event) | | | | `account-summary`, `statement-worker` | summary, statements | | `accounts` |
| 11 | Bank clerk | `ApproveOverdraft` or `ReverseWithdrawal` | `Account` | `OverdraftApproved` or `WithdrawalReversed` | decision on a dead letter (ADR-116) | | | `accounts` |
| 12 | Customer | `BlockCard` | `Account` (`Card`) | `CardBlocked` | | `card_current` | | `accounts` |

Hotspots go to `doc/design/open_issues.md`; none are open.
