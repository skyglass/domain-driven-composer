# Apply Every Event Once per Handler

`req~apply-every-event-once-per-handler~1`

Delivery must be at least once, and the framework must make every effect happen once: a handler's database effects commit in the same transaction as its processed mark, a handler with an outside effect receives an idempotency key derived from the event and the handler, and every producer (a generated repository, the command gateway, the JDBC driver, an event-sourcing message) carries an idempotency key that the gateway and the database honor on a resend; a handler that declares neither is refused at build time.

Status: proposed

Covers:
- `feat~composition~1`

Needs: scn
