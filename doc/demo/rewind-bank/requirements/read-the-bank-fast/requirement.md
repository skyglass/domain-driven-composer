# Read the Bank Fast

`req~rewind-bank.read-the-bank-fast~1`

Every read of the bank (a customer's balance, a card's status, a statement, a report) must be answered from generated current, history, or typed event tables, without parsing events or replaying them.

Status: proposed

Covers:
- `feat~rewind-bank~1`

Needs: scn
