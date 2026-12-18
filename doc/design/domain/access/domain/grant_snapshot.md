# Grant Snapshot

`dom~grant-snapshot~1`

The Grant Snapshot holds what PostgreSQL's catalog said about one schema of a reference at its last refresh: for
every role that may use the schema, its privileges on each column of each table, `DELETE` on each table, `USAGE` on
the sequences of the tables' column defaults, and whether it bypasses a table's row-level security (ADR-146,
`decide-asynchronous-writes-by-grant-snapshots`). PostgreSQL resolved each privilege, so a privilege held through
`PUBLIC`, through a role, or as owner counts as PostgreSQL counts it. It decides an asynchronous write of a session's
role as PostgreSQL would:

* an `INSERT` needs `INSERT` on the columns it writes, every column without a column list, and `USAGE` on the
  sequence of each column default it leaves to the database; an `UPDATE` needs `UPDATE` on the columns it sets; a
  `DELETE` needs `DELETE` on the table; every write needs `SELECT` on the columns it reads and `USAGE` on the
  schema. A missing privilege refuses the write with SQLSTATE `42501` and `E-SGC-122`, which names it.
* a table with row-level security refuses the write with `0A000` and `E-SGC-123`, unless the role bypasses it,
  because the snapshot cannot evaluate a policy.
* a session that changed its role refuses the write with `0A000` and `E-SGC-124`.
* a write the snapshot cannot decide, a `MERGE`, one that reads another relation, or one that calls a sequence
  function, is refused with `0A000` and `E-SGC-126`.
* a snapshot older than its maximum age, or none, refuses the write with the retryable `57P03` and `E-SGC-125`.

It covers a write only when it is no older than its maximum age and knows the write's table and every column the write
names; the gateway reads the grants of a schema at once when its snapshot does not cover a write, so a table or a
column created after the last refresh is decided by its grants, and `E-SGC-125` means that the catalog cannot be read.
A write it refuses for a missing privilege is decided again by a fresh grant read ([Fresh Grant Reads](fresh_grant_reads.md)).

Its rules are the scenarios of [grant_snapshot.feature](grant_snapshot.feature), run by
`GrantSnapshotDomainAcceptanceTest`.

Needs: scn
