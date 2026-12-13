# Group Entry

`dom~group-entry~1`

A Group Entry is what an instance proposes to the instance group: its kind, its idempotency key, and metadata only,
such as an object's key and positions, never the data it refers to, which stays in object storage (ADR-196). So an
entry holds at most 64 KiB of metadata, and a larger one is refused before it reaches the group. Its rules are the
scenarios of [group_entry.feature](group_entry.feature), run by `GroupEntryDomainAcceptanceTest`.

Needs: scn
