# Signing Key Refresh

`req~signing-key-refresh~1`

An administrator shall be able to make every gateway instance stop accepting tokens of a Keycloak signing key that was
removed after it leaked, at once and without a restart. The call shall answer the signing key IDs now in use, be safe to
repeat, and be refused to anyone but an administrator. While Keycloak cannot be reached, no token shall be accepted
until it answers again, and the refresh shall still reach the other instances.

Status: proposed

Covers:
- `feat~access~1`

Needs: scn
