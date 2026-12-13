# Replay the Transaction Log

`req~replay-transaction-log~3`

An administrator must be able to register another PostgreSQL database as a
replay target with a baseline position. Applying the log from that position
must give the same table contents as on every other target that applied the
same log, including recorded skips. A replay applies each entry in the form it
records, canonical SQL or rows, and never evaluates the values of a row again.
An interrupted replay must resume without changing the result.

Status: proposed

Covers:
- `feat~log-apply~1`

Needs: scn