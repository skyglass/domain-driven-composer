# Explicit Reference Execution

`req~explicit-reference-execution~1`

A client must be able to run a statement outside the log only when it explicitly chooses one of two limits: run it
only on a reference that cannot be replaced, or run it on the current reference with the knowledge that a promotion
loses its changes. A statement that writes a logged table, or that the gateway cannot parse, must be refused even
then. A statement that requires a static reference must be refused, with nothing run, when the reference is not
static. The statement's result or the database's error must be returned to the client.

Status: proposed

Covers:
- `feat~write-intake~1`

Needs: scn
