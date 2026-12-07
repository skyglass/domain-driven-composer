# Park Events That a Replay Cannot Apply

`req~park-events-that-a-replay-cannot-apply~1`

When a replay after a correction finds a later event that now breaks a rule of its aggregate, the composer must park that event and every later event of the stream as dead letters, with the rule's error code, keep the state at the last event that still applies, mark the aggregate as waiting for a decision, and replay the parked events through the same handlers when a person retries or discards them; a dead letter is itself an event-sourced aggregate that can be read as of any time.

Status: proposed

Covers:
- `feat~composition~1`

Needs: scn
