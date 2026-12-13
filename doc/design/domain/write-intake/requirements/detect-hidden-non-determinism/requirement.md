# Detect Hidden Non-Determinism

`req~detect-hidden-non-determinism~1`

The service must also fix or reject values that a statement's text does not show: column defaults of omitted columns
and of the `DEFAULT` keyword, identity columns, results that depend on an order of rows the statement does not fix, and
views and system tables it reads. A write that cannot be proven safe because metadata is not known yet must be rejected
so that the producer retries.

Status: proposed

Covers:
- `feat~write-intake~1`

Needs: scn
