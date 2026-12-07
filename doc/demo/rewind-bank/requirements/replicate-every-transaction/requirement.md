# Replicate Every Transaction

`req~rewind-bank.replicate-every-transaction~1`

Every transaction of the bank, corrections and decisions included, must reach the replica database in commit order with a checksum chained over every transaction.

Status: proposed

Covers:
- `feat~rewind-bank~1`

Needs: scn
