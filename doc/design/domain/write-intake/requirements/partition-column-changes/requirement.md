# Change Partition Columns Without Reordering or Duplicating Writes

`req~partition-column-changes~1`

When the routing definition of a table changes, every service instance must
route that table by the same routing version from one durable global-log
switch position. Writes accepted before the switch must not apply after
writes accepted after it in the affected ordering scope. A retry with an
already accepted correlation ID must return its original acknowledgement,
and a request sent with stale routing must refresh and retry internally
without another append or producer-visible outcome.

This requirement defines the common transition protocol only. The schema
release's partition declaration, schema changes and failover, and
range transitions decide which changes create a transition.

Status: proposed

Covers:
- `feat~write-intake~1`

Needs: scn
