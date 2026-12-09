# Pass Statements Through Unchanged

`req~pass-statements-through-unchanged~1`

Every statement a client sends through the gateway must reach the reference database unchanged, and its result, error, and transaction behavior must reach the client as if it had connected to the database directly; a statement whose route the gateway does not serve yet must be answered as a database error that names the gateway's error code and its mitigation.

Status: proposed

Covers:
- `feat~statement-intake~1`

Needs: scn
