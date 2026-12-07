# Replay Events into Event Handlers

`req~replay-events-into-event-handlers~1`

An event processor of a client application must receive the events it handles in global order and keep its position; resetting it must call its reset handler and replay every event from the start or up to a time, so that a projection of the application can be rebuilt and taken back in time.

Status: proposed

Covers:
- `feat~composition~1`

Needs: scn
