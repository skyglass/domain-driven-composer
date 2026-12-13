# Verify a Database at Decisive Moments

`req~verify-a-database-at-decisive-moments~1`

A database must be compared with the reference when it finishes its baseline, before a planned promotion to
reference, and when an administrator asks. A difference must block the affected tables and start their repair, and a
planned promotion must wait until the comparison passes. After a failover, the former reference must return as a
database that needs a new baseline.

Status: proposed

Covers:
- `feat~log-operations~1`

Needs: scn
