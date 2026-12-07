# Deliver Events to Their Channels

`req~deliver-events-to-their-channels~1`

Every event must reach each channel its annotation names, in stream order, at least once, from an outbox written in the same transaction as the event; a channel consumer confirms the last position it has processed and receives nothing twice after that.

Status: proposed

Covers:
- `feat~composition~1`

Needs: scn
