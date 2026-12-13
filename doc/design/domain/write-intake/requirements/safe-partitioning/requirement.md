# Safe Partitioning

`req~safe-partitioning~2`

A transaction may be routed to a partition bucket only when applying it in
a different order relative to other buckets cannot change the final
contents of any target: it must not change the value of a partition
column, it may touch a table with derived partition columns only if its
primary key contains them, it may only touch a table with a foreign key to another
table if a co-partition mapping to the parent's partition columns exists,
and its partition values must come only from literals and typed
parameters. Partition columns declared in the schema release override
every derived rule: a table is routed by its declared columns even when its
primary key lies outside them, and a key violation caused by reordering goes
to the data error policy. PostgreSQL has no unique constraint, so the derived
default is the first column of the primary key. Every other transaction must
go to the global log. The rules
must be evaluated with the metadata of the reference database, and
administrators must see why a table is not partitionable.

Status: proposed

Covers:
- `feat~write-intake~1`

Needs: scn
