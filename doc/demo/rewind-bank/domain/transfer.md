# Transfer

`dom~rewind-bank.transfer~1`

A movement of money from one account to another, with its own lifecycle: requested, completed, or failed. Its rules are the scenarios of [transfer.feature](transfer.feature), run by `RewindBankDomainAcceptanceTest` on the
generated aggregate with the given-when-then fixture (ADR-96).

Status: proposed

Covers:
- `feat~rewind-bank~1`

Needs: scn
