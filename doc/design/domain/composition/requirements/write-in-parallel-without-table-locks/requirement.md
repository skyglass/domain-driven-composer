# Write in Parallel Without Table Locks

`req~write-in-parallel-without-table-locks~1`

Saves of different aggregates must never wait for each other: a save takes only the row locks of its own stream, a conflict on the same stream is refused by its expected version and retried, and processors read committed events in commit order through a visibility horizon instead of serializing writers with a table or global lock.

Status: proposed

Covers:
- `feat~composition~1`

Needs: scn
