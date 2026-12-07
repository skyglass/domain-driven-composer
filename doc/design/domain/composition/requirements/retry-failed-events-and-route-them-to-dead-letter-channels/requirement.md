# Retry Failed Events and Route Them to Dead-Letter Channels

`req~retry-failed-events-and-route-them-to-dead-letter-channels~1`

Every consumer group must retry an event its handler fails on by a configured policy (attempts, backoff, errors that are not retried), then route it to the group's dead-letter channel, holding back the later events of the same stream for that group while other streams continue; a person or a rule must be able to decide on a dead letter (retry, skip with a reason, or route it to another handler) as often as needed, each decision recorded and applied once.

Status: proposed

Covers:
- `feat~composition~1`

Needs: scn
