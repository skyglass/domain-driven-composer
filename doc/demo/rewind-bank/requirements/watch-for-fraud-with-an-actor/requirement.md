# Watch for Fraud with an Actor

`req~rewind-bank.watch-for-fraud-with-an-actor~1`

A fraud watch per customer, written as an event-sourced actor with the product's own annotations, must block a card after three withdrawals within a minute, as an event of its own, on whichever node owns the customer.

Status: proposed

Covers:
- `feat~rewind-bank~1`

Needs: scn
