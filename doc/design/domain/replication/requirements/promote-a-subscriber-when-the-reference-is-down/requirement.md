# Promote a Subscriber When the Reference Is Down

`req~promote-a-subscriber-when-the-reference-is-down~1`

When the reference database has been unreachable for longer than the configured time, the gateway must promote the most advanced subscriber to reference and route new sessions to it; a shorter outage must promote nothing.

Status: proposed

Covers:
- `feat~replication~1`

Needs: scn
