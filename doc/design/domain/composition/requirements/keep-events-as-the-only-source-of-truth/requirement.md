# Keep Events as the Only Source of Truth

`req~keep-events-as-the-only-source-of-truth~1`

Every save must be one event-sourcing transaction of SQL: its events are appended to the time-series event table, which is append-only and immutable, and the state table is only the current state derived from them, in the same transaction; the state of any aggregate, now or as of any past time, must be rebuildable by replaying its events, and a rebuild must give the same state as the stored one.

Status: proposed

Covers:
- `feat~composition~1`

Needs: scn
