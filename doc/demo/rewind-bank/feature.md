# Rewind Bank

`feat~rewind-bank~1`

The product ships Rewind Bank, a small event-sourced bank built only with the product's annotations, generated
repositories, and gateway, that shows every promise of the product on a domain anyone understands: accounts,
transfers, interest, travel back in time, corrections by replay, dead letters, replication, and evolution.

Status: proposed

Covers:
- `feat~domain-driven-composer~1`

Needs: req, dom

## Requirements

| Requirement | First issue |
|-------------|-------------|
| [`req~rewind-bank.manage-accounts~1`](requirements/manage-accounts/requirement.md) Manage Accounts | `005.1` |
| [`req~rewind-bank.transfer-money-between-customers~1`](requirements/transfer-money-between-customers/requirement.md) Transfer Money Between Customers | `005.1` |
| [`req~rewind-bank.credit-interest~1`](requirements/credit-interest/requirement.md) Credit Interest | `005.1` |
| [`req~rewind-bank.save-every-change-as-events~1`](requirements/save-every-change-as-events/requirement.md) Save Every Change as Events | `007` |
| [`req~rewind-bank.show-a-balance-as-it-was~1`](requirements/show-a-balance-as-it-was/requirement.md) Show a Balance as it Was | `009` |
| [`req~rewind-bank.correct-a-wrong-deposit~1`](requirements/correct-a-wrong-deposit/requirement.md) Correct a Wrong Deposit | `023` |
| [`req~rewind-bank.park-events-that-a-correction-breaks~1`](requirements/park-events-that-a-correction-breaks/requirement.md) Park Events that a Correction Breaks | `023.1` |
| [`req~rewind-bank.replicate-every-transaction~1`](requirements/replicate-every-transaction/requirement.md) Replicate Every Transaction | `018` |
| [`req~rewind-bank.accept-payments-from-a-feed~1`](requirements/accept-payments-from-a-feed/requirement.md) Accept Payments from a Feed | `022` |
| [`req~rewind-bank.read-balances-from-the-replica~1`](requirements/read-balances-from-the-replica/requirement.md) Read Balances from the Replica | `020` |
| [`req~rewind-bank.add-a-currency-without-breaking-older-clients~1`](requirements/add-a-currency-without-breaking-older-clients/requirement.md) Add a Currency Without Breaking Older Clients | `021` |
| [`req~rewind-bank.serve-many-customers-in-parallel~1`](requirements/serve-many-customers-in-parallel/requirement.md) Serve Many Customers in Parallel | `014.1` |
