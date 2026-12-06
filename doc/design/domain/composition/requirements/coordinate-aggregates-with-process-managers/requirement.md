# Coordinate Aggregates with Process Managers

`req~coordinate-aggregates-with-process-managers~1`

A developer must be able to coordinate several aggregates with a process manager: a class marked `@ProcessManager` whose `@ProcessEventHandler(associationProperty)` methods receive the events that carry the same value of that property, with markers for the event that starts an instance and the event that ends it; each instance's state is event-sourced, so it can be read as of any time and replayed, and any application instance can continue it.

Status: proposed

Covers:
- `feat~composition~1`

Needs: scn
