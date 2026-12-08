# Impacts External Interfaces / APIs

Yes. Clients reach the gateway through the PostgreSQL wire protocol, its database-neutral protocol over WebSocket, and the REST administration API.

## Main Threats

### Channel Binding Is Downgraded
`thrt~channel-binding-is-downgraded~1`

A gateway that ended TLS with a certificate of its own would force clients to turn SCRAM channel binding off, so a man in the middle could relay their password logins unnoticed (DB-1). Threat model: row T5.

Status: proposed

Covers:
- `req~open-sessions-with-the-clients-own-login~1`

Needs: dsn

## Required Controls

* keep the clients' drivers' defaults, including `channel_binding=require`
* answer every refusal with an error code and a mitigation, never with data the caller may not see

## Mitigations

| Threat | Decisions |
|---|---|
| `thrt~channel-binding-is-downgraded~1` | ADR-161 `dsn~database-certificate-at-the-gateway~1` |

## Residual Risk and Open Threats

* Open: the REST API's input validation and scanning (`build-the-rest-api-foundation-with-problem-details`, OWASP ZAP baseline).
