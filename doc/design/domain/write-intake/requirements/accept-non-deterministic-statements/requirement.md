# Accept Non-Deterministic Statements

`req~accept-non-deterministic-statements~2`

The service must accept statements with non-deterministic functions and fix
their values before logging, so that every application of the log gives the
same result: per-statement constants take the acceptance time of their log
entry, and per-row values are generated or derived. A write that cannot be proven to give the same result on
every database, a function off the allowlist, an unregistered script, a source
outside the transaction log, or text the classifier does not understand, must be
rejected with a reason that says what to do instead; no table can choose to
allow differences. Statements with external effects are never logged. A transaction with one rejected statement is rejected as a
whole.

Status: proposed

Covers:
- `feat~write-intake~1`

Needs: scn
