# Translate Event-Sourcing Messages into SQL

`req~translate-event-sourcing-messages-into-sql~1`

A client that does not use the generated repositories must be able to send an event-sourcing message (the aggregate, its identity, the expected version, an idempotency key, and the events with their versions and data, as JSON) through the database protocol or the REST API; the gateway must validate it against the published domain schema and run the same SQL of the dialect that the generated repository runs, with the same answers and refusals.

Status: proposed

Covers:
- `feat~statement-intake~1`

Needs: scn
