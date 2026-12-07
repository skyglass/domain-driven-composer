# Group Event Handlers into Consumer Groups

`req~group-event-handlers-into-consumer-groups~1`

A developer must be able to put event handlers into named consumer groups (`@ConsumerGroup`), each receiving every event once, split into a configured number of segments that the running nodes of the application claim and rebalance in the database, so that the number of nodes can change without configuration of the others and without losing or repeating an event.

Status: proposed

Covers:
- `feat~composition~1`

Needs: scn
