# Protect Log Data at Rest

`req~protect-log-data-at-rest~1`

SQL text and parameters must be encrypted in the log store and must never
appear in API responses, logs, events, error messages, or the apply history.
PostgreSQL error codes may be shown.

Status: proposed

Covers:
- `feat~transaction-log~1`

Needs: scn

