# Check the Provided Grants at Readiness

`req~check-the-provided-grants-at-readiness~1`

An instance must report ready only when every role and grant it needs, provided by the DBA, exists; otherwise it must report each missing role or grant, and must never create or grant one itself.

Status: proposed

Covers:
- `feat~access~1`

Needs: scn
