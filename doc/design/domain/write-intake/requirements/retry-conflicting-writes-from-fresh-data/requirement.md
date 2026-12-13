# Retry Conflicting Writes from Fresh Data

`req~retry-conflicting-writes-from-fresh-data~1`

A write refused for a conflict must be retried by reading again at or after the position that decided the conflict,
building the write from that read, and submitting it as a new write with a new idempotency key. Submitting the same
write again with the key of the refused one must not count as a retry: it must return the original refusal.

Status: proposed

Covers:
- `feat~write-intake~1`

Needs: scn
