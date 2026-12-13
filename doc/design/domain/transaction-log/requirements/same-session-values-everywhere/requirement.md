# Same Session Values Everywhere

`req~same-session-values-everywhere~2`

A logged statement must store the same values on the reference, on every subscribed database, and in every replay,
although PostgreSQL interprets the same SQL differently depending on session and system parameters. Every statement on a
replicable virtual schema must run with one declared set of session parameters, the same on every database and for every client, never with a database's own defaults. A client must not change them through the gateway: a session statement
that repeats a declared value changes nothing; one that sets another value, an execution-only parameter, or an unknown
parameter must be rejected with a reason that names the parameter. A database whose values differ from the declared set
must be reported, naming the database, the parameter, and both values, and a target with such a difference must be
paused. Delegated statements and reads must run with the same declared values.

Status: proposed

Covers:
- `feat~transaction-log~1`

Needs: scn
