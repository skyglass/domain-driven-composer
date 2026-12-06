# Replicate Journaled Schemas to Subscribers

`req~replicate-journaled-schemas-to-subscribers~1`

Every committed transaction of a journaled schema must be applied to each subscriber once, in commit order, with the subscriber's applied position stored in the same transaction.

Status: proposed

Covers:
- `feat~replication~1`

Needs: scn
