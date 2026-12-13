# Elect One Leader Among the Gateway's Instances

`req~elect-one-leader-among-the-gateways-instances~1`

The gateway's instances must elect exactly one leader among themselves, elect another within three election timeouts when
it stops, and keep every entry that a majority of them acknowledged when any one instance is lost; an instance that
knows no leader must report itself not ready, and every instance must show the leader, its term, and the peers in its
readiness details and metrics, so that an operator sees who leads.

Status: proposed

Covers:
- `feat~operations~1`

Needs: scn
