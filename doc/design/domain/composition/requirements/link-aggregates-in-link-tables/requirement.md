# Link Aggregates in Link Tables

`req~link-aggregates-in-link-tables~1`

A reference from one aggregate to another must be stored as a row of an append-only link table of its own, keyed by the hash keys of both aggregates with the role of the reference, so that relationships and their history are joined with SQL without changing either aggregate.

Status: proposed

Covers:
- `feat~composition~1`

Needs: scn
