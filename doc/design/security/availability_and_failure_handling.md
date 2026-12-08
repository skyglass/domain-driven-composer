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
| `thrt~a-client-exhausts-the-gateways-resources~1` | ADR-86 `dsn~parallel-sessions-with-backpressure~1`, ADR-143 `dsn~credit-based-backpressure-for-client-transactions~1` |

## Residual Risk and Open Threats

* Open: the threats to availability (`define-degraded-operation-when-a-dependency-is-unavailable`, `write-the-threat-model`).
