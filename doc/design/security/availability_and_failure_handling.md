# Availability and Failure Handling

Yes. The gateway stands between clients and their database, so its failures are theirs.

## Main Threats

### A Client Exhausts the Gateway's Resources
`thrt~a-client-exhausts-the-gateways-resources~1`

A client that opens sessions or sends work faster than the database applies it would take the threads, connections, and memory that every other client shares. Threat model: row T8.

Status: proposed

Covers:
- `constr~horizontal-scalability~1`

Needs: dsn

## Required Controls

* fail closed, and keep what can work running when a dependency is down

## Mitigations

| Threat | Decisions |
|---|---|
| `thrt~a-client-exhausts-the-gateways-resources~1` | ADR-86 `dsn~parallel-sessions-with-backpressure~1`, ADR-143 `dsn~credit-based-backpressure-for-client-transactions~1`, ADR-181 `dsn~postgresql-protocol-entry-point~1` (at most `ddc.gateway.protocol.max-sessions` protocol sessions per instance, one more refused with `53300`), ADR-186 `dsn~websocket-sessions-slow-a-fast-client-down~1`, ADR-187 `dsn~autocommit-results-stream-with-a-cursor~1` |

## Residual Risk and Open Threats

* Open: the threats to availability (`define-degraded-operation-when-a-dependency-is-unavailable`, `write-the-threat-model`).
* Open: the session limit counts an instance's sessions, not a client's, so one client, or a stolen login, can take
  every session of an instance and lock the others out; each client role's `CONNECTION LIMIT` at the database bounds it
  (`let-the-database-bound-what-a-compromised-gateway-can-do`, maintainer, 2026-12-10).
