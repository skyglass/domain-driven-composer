# Operations Glossary

The ubiquitous language of the operations bounded context (naming: ADR-23). Actors and shared terms are in the [global glossary](../glossary.md).

| Term | Definition |
|---|---|
| Configuration database | The gateway's own database (PostgreSQL), shared by every instance, migrated by Flyway. |
| Administrator action | A change made through the admin REST API, recorded with who made it and when. |
| Error code | The stable code of a message (`E-`, `W-`, `F-` with the module's prefix), with its mitigations. |
| Instance group | The Raft group of all the installation's gateway instances (ADR-196): it elects one leader and orders its entries. |
| Peer | One instance's member of the instance group, with its own storage of the group's log and snapshots. |
| Leader | The one peer that orders the entries in a term; the others forward their proposals to it. |
| Leader-only job | A job that runs once in the whole installation: only on the leader, started and stopped by its leadership; its last success is a committed heartbeat (ADR-196). |
| Leader job failure | A failed run of a leader-only job, local (three in a row transfer the leadership) or of a dependency (only alerts). |
| Leader term fence | The newest term a leader-only job wrote with, kept in the configuration database; a write with an earlier term is refused in its own transaction (ADR-201). |
| Term | The number of an election; a later term ends the leadership of every earlier one (ADR-201). |
| Group entry | A proposal of at most 64 KiB of metadata, acknowledged once a majority of the peers stored it; the data it refers to stays in object storage. |
| Entry applier | A registered state machine that applies the committed entries of its kind in order, once, and restores itself from its snapshot. |
| Listener | A peer that receives the entries but does not vote, as a peer that lost its storage is until it caught up. |
| Committed entry | A group entry that a majority of the peers stored, with its index in the group's log and its term. |
| Peer role | What a peer does in the current term: leader, follower, candidate, listener, or stopped. |
