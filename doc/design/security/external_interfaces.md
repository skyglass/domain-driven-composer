<!-- Kept current by the maintain-security-considerations skill; issue write-the-threat-model completes it. -->
# External Interfaces and APIs

Yes.

Clients reach the gateway through the PostgreSQL wire protocol, its database-neutral protocol over WebSocket, and the
REST administration API.

## Threats

### Channel Binding Is Downgraded
`thrt~channel-binding-is-downgraded~1`

A gateway that ended TLS with a certificate of its own would force clients to turn SCRAM channel binding off, so a man in the middle could relay their password logins unnoticed (DB-1).

Status: proposed

Needs: dsn

## Required Controls

* keep the clients' drivers' defaults, including `channel_binding=require`
* answer every refusal with an error code and a mitigation, never with data the caller may not see

## Mitigations

* `dsn~database-certificate-at-the-gateway~1` (ADR-161) mitigates `thrt~channel-binding-is-downgraded~1`.

## Applicable Questions

* Is every endpoint authenticated, and is its input validated?
* Which protocol security do clients keep by default?
