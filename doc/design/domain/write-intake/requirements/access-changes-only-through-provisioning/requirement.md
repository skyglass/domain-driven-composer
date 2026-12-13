# Access Changes Only Through Provisioning

`req~access-changes-only-through-provisioning~1`

The service must refuse every statement that changes database users, roles, privileges, connections, consumer groups,
schema ownership, or the system, and every statement that switches the session's user, whoever sends it, also in a
direct schema and whatever a client's statement policy allows. Such changes reach the databases only through the
provisioning of the reviewed access model, so that every database keeps the same access. A refusal names the
statement's class and provisioning, never the statement's text, so that a password in it is not repeated.

Status: proposed

Covers:
- `feat~write-intake~1`

Needs: scn
