# Separated Administrator Duties

`req~separated-administrator-duties~1`

No administrator holds every right. A security administrator manages the gateway's security (its signing keys and the
statement policies), a schema administrator administers only the schemas its `schema-admin:<SCHEMA>` roles name, an
operator operates the log, and an auditor reads everything an administrator did and changes nothing. Each of them
reaches exactly the endpoints of its duty; any other call is answered `403`, and an administrator of one schema neither
reads nor changes another schema. Every administrator action is recorded with who, what, which scope, and the result,
and the auditor can read it on every instance.

Status: proposed

Covers:
- `feat~access~1`

Needs: scn

