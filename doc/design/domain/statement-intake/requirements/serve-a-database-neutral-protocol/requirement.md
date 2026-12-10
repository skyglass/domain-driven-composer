# Serve a Database-Neutral Protocol

`req~serve-a-database-neutral-protocol~1`

The gateway must serve a protocol of its own that works the same for every database provider: a client logs in with
its own database password, its access token, or its client ID and secret, names the protocol version it speaks, and
runs statements, batches, prepared statements, chunked fetches, cancels, transactions, attributes, and metadata
queries, which the schema's provider runs in a session of the client's own login; a refused login, an unknown
version, a browser page's handshake, a first message other than the login, and an oversized message are refused with
an error code and a mitigation; its sessions share the session limit and the drain of the database's own protocol.

Status: proposed

Covers:
- `feat~statement-intake~1`

Needs: scn
