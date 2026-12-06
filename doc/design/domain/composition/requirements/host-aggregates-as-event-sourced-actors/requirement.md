# Host Aggregates as Event-Sourced Actors

`req~host-aggregates-as-event-sourced-actors~1`

Each aggregate instance must run as an actor on the one node that owns its segment: its commands queue in a bounded mailbox and run one at a time, its state stays in memory while it is active and is recovered from its snapshot and events, it is passivated when idle, it is restarted from its events when a handler fails, and it moves to another node when its node stops, so that commands of one aggregate never conflict and the events stay the only source of truth.

Status: proposed

Covers:
- `feat~composition~1`

Needs: scn
