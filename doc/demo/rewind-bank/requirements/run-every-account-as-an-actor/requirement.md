# Run Every Account as an Actor

`req~rewind-bank.run-every-account-as-an-actor~1`

Every account and every transfer must run as an actor on the node that owns it, so the commands of one account never conflict, idle accounts cost no memory, and a lost node loses no command.

Status: proposed

Covers:
- `feat~rewind-bank~1`

Needs: scn
