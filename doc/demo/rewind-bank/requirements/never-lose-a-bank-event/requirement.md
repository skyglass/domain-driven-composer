# Never Lose a Bank Event

`req~rewind-bank.never-lose-a-bank-event~1`

No event of the bank may stay unprocessed by any consumer group: failures are retried by policy, then routed to a dead-letter channel where a person decides, as often as needed, and every effect happens once.

Status: proposed

Covers:
- `feat~rewind-bank~1`

Needs: scn
