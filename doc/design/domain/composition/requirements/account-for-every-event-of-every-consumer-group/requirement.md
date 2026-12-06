# Account for Every Event of Every Consumer Group

`req~account-for-every-event-of-every-consumer-group~1`

For every consumer group, every event up to the visibility horizon must be accounted for as handled, skipped by a recorded decision, or waiting in a dead-letter channel; lag, dead letters, and unaccounted events must be visible as metrics and in health, and a group must keep processing when nodes fail, because standby nodes take over expired claims.

Status: proposed

Covers:
- `feat~composition~1`

Needs: scn
