# Answer As-Of Queries Across Aggregates from Point-in-Time Tables

`req~answer-as-of-queries-across-aggregates-from-point-in-time-tables~1`

The state of every aggregate of a type at the declared points in time (for example the end of each day) must be readable from a point-in-time table with one row per aggregate and point, derived from the events and rebuildable, so that a question about many aggregates at a time needs no scan of every validity period.

Status: proposed

Covers:
- `feat~composition~1`

Needs: scn
