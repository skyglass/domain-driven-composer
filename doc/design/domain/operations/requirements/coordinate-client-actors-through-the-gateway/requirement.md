# Coordinate Client Actors Through the Gateway

`req~coordinate-client-actors-through-the-gateway~1`

The gateway must coordinate the nodes of client applications: a node registers with the gateway, the gateway assigns the segments of consumer groups and actors to the registered nodes, rebalances them when nodes join or leave, and fences a node that lost its segments with an epoch, keeping memberships and assignments as event-sourced aggregates in the configuration database, so clients need no coordination of their own.

Status: proposed

Covers:
- `feat~operations~1`

Needs: scn
