# Role-Based Access Control

`req~role-based-access-control~2`

Every REST endpoint except health must require authentication. Submitting
statements requires the producer role and a role for every schema the statement touches, as owner, writer, or reader, viewing log status and history
requires the operator role, and skipping log entries or registering replay
targets requires the administrator role. Anonymous calls must receive `401`
and authenticated calls lacking the role must receive `403`.

Status: proposed

Covers:
- `feat~access~1`

Needs: scn

