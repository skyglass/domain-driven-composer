# Schedule Durable Deadlines

`req~schedule-durable-deadlines~1`

An aggregate or a process manager must be able to schedule a deadline that is recorded as an event, survives the loss of any node, fires once as a call of its deadline handler on the actor that owns the aggregate, and can be cancelled; scheduled, fired, and cancelled deadlines must be readable as of any time.

Status: proposed

Covers:
- `feat~composition~1`

Needs: scn
