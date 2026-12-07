# Rewind Bank Glossary

| Term | Meaning |
|---|---|
| Account | The money of one customer, with a balance that never goes below zero unless an overdraft is approved. |
| Transfer | A movement of money from one account to another: requested, then completed or failed. |
| Interest | A percentage of the balance at the moment it is credited. |
| Correction | An event that replaces a wrongly recorded event; every later event of the stream is replayed. |
| Needs a decision | The mark of an account whose replay parked an event as a dead letter. |
| Overdraft | An approved limit below zero for one account. |
| Statement | The customer's list of movements, written by `statement-worker` from channel `ledger`. |
