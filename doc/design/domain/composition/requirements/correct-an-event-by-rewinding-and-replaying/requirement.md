# Correct an Event by Rewinding and Replaying

`req~correct-an-event-by-rewinding-and-replaying~1`

A wrong event must be correctable without changing history: a correction event names the wrong event and its right content, the state is rebuilt by rewinding to the wrong event and replaying every later event with the correction, and both the wrong event and the correction stay readable with SQL.

Status: proposed

Covers:
- `feat~composition~1`

Needs: scn
