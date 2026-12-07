# Rewind and Replay from Snapshots

`req~rewind-and-replay-from-snapshots~1`

A developer must be able to configure snapshots per aggregate, every so many events, at the declared points in time, or both, written inline or in the background, with a revision; loading, travelling back in time, and replaying after a correction must start from the latest usable snapshot and apply only the later events, and the result must equal a replay from the first event.

Status: proposed

Covers:
- `feat~composition~1`

Needs: scn
