# Bound and Drain Protocol Sessions

`req~bound-and-drain-protocol-sessions~1`

The gateway must take at most a configured number of protocol sessions per instance and refuse one more with the database's answer to too many connections and a mitigation; when an instance drains, it must accept no new session, end its idle sessions at once so that their clients reconnect to another instance, and let a session in a transaction finish within the drain timeout.

Status: proposed

Covers:
- `feat~statement-intake~1`

Needs: scn
