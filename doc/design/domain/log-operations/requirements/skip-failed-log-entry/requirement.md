# Skip a Failed Log Entry

`req~skip-failed-log-entry~2`

A log transaction that halts its target (because its table's policy is to
halt, or because the error is a schema error on the reference, a timeout
beyond the retry limit, an authorization error, or an unknown error) must
stop that target at its position. An administrator must be able to skip
the halted transaction with a scope: `GLOBAL` records the skip as a log
entry, so that every target and every replay skips it; `TARGET` skips it
only on that target and marks the affected tables of that target as
diverged. Skipping a target that is not halted must be rejected.

Status: proposed

Covers:
- `feat~log-operations~1`

Needs: scn