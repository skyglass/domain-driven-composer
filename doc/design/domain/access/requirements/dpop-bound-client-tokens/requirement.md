# DPoP-Bound Client Tokens

`req~dpop-bound-client-tokens~1`

A confidential client's access token must be bound to a key the client holds, and every request must prove that the
client holds it. A token without that binding, a bound token sent without proof, and a proof that was already used
must be refused as unauthenticated.

Status: proposed

Covers:
- `feat~access~1`

Needs: scn
