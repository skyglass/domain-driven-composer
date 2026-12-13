# Find and Repair Differences

`req~find-and-repair-differences~1`

The product must compare a database's logged tables with the reference's at the moments a database becomes
trusted: after a new subscriber's or replay target's baseline, before a planned promotion to reference, and when an
administrator asks. A table that differs must be blocked and repaired from the reference until checksums prove it
equal. Every logged table is compared, client replicated schemas included; an independent sandbox, which exists on
one database only, never is. A table without an enabled primary key is not compared unless an administrator chose a
key or a whole-table check for it. No row values leave a database for a comparison.

Status: proposed

Covers:
- `feat~log-operations~1`

Needs: scn
