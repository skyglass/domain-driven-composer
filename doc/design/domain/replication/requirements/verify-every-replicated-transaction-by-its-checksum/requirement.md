# Verify Every Replicated Transaction by Its Checksum

`req~verify-every-replicated-transaction-by-its-checksum~1`

Every journal entry must carry a checksum of its transaction's rows chained to the checksum of the previous entry, computed on the reference; each subscriber must compute the same checksum from the rows it applied and stop applying, reporting the entry and the differing rows, when they differ, so that a lost, reordered, or changed transaction and a direct write to a subscriber are detected; an unreachable subscriber must not delay the client and must catch up in order.

Status: proposed

Covers:
- `feat~replication~1`

Needs: scn, thrt
