# Coordinated Release Rollout

`req~coordinated-release-rollout~1`

A schema release or an access-model release must reach the clients it affects through one rollout that a deployment
manager approves. Before the approval, each affected client's new instances must wait without traffic while its old
instances keep serving, and the deployment manager must see which clients are ready. Nothing disruptive may start
before the approval, and an approval must name the release and expire. After the switch, the new instances must
become ready and the old ones must stop getting traffic. The time in which a client could not serve must be recorded.

Status: proposed

Covers:
- `feat~access~1`

Needs: scn
