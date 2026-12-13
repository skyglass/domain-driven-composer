# Store Each Write in a Safe Log Format

`req~log-format~1`

The log must store each write either as canonical SQL, which every database runs, or as the rows the reference
changed, which every database applies without evaluating anything, and it must record which, so that a replay decides
nothing again. A write that can be stored neither way, or only in a way the administrator's log format or row limit
forbids, must be refused before it is acknowledged. A transaction over several tables keeps its statements and rows in
order, as one atomic entry.

Status: proposed

Covers:
- `feat~transaction-log~1`

Needs: scn
