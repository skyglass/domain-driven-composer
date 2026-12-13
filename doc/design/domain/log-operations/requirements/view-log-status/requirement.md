# View Log Status

`req~view-log-status~1`

An operator must be able to see the log head position and, for every target,
its applied position, lag in transactions, age of the oldest unapplied
entry, and whether it is applying or halted (with the halted position and
failure category). The status must be the same on every service instance.

Status: proposed

Covers:
- `feat~log-operations~1`

Needs: scn