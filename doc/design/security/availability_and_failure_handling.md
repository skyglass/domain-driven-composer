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

### A Former Leader Acts After Its Successor
`thrt~a-former-leader-acts-after-its-successor~1`

An instance that led the instance group may only be paused (a long garbage collection) or cut off from its peers, not
stopped; when it resumes, its leader-only job would write to the configuration database while the new leader's job
does the same, twice or out of order. Threat model: row T16.

Status: proposed

Covers:
- `constr~horizontal-scalability~1`

Needs: dsn

## Required Controls

* fail closed, and keep what can work running when a dependency is down

## Mitigations

| Threat | Decisions |
|---|---|
| `thrt~a-former-leader-acts-after-its-successor~1` | ADR-196 `dsn~raft-groups-coordinate-the-gateway~1` (a job starts and stops with the leader notifications, and losing the leadership cancels its run), ADR-201 `dsn~restart-only-when-the-previous-execution-cannot-act~1` (the run's writes carry its term, and the configuration database refuses an earlier term in the same transaction, `E-SGC-65`) |
| `thrt~a-client-exhausts-the-gateways-resources~1` | ADR-207 `dsn~statement-nesting-limit-before-parsing~1` (a deeply nested statement is refused before the parser runs), ADR-86 `dsn~parallel-sessions-with-backpressure~1`, ADR-143 `dsn~credit-based-backpressure-for-client-transactions~1`, ADR-181 `dsn~postgresql-protocol-entry-point~1` (at most `sgc.gateway.protocol.max-sessions` protocol sessions per instance, one more refused with `53300`), ADR-186 `dsn~websocket-sessions-slow-a-fast-client-down~1`, ADR-187 `dsn~autocommit-results-stream-with-a-cursor~1`; ADR-209 `dsn~bounded-statement-analysis~1` (the analysis cache keeps a bounded number of texts, none longer than its limit); ADR-149 `dsn~buffered-asynchronous-writes~1` (a buffered schema's backlog past `sgc.gateway.buffer.max-backlog` refuses a new asynchronous transaction with a retryable `53400`, `E-SGC-95`, and the apply waits at most 5 s for a client's lock) |

## Residual Risk and Open Threats

* Open: the threats to availability (`define-degraded-operation-when-a-dependency-is-unavailable`, `write-the-threat-model`).
* Open: the session limit counts an instance's sessions, not a client's, so one client, or a stolen login, can take
  every session of an instance and lock the others out; each client role's `CONNECTION LIMIT` at the database bounds it
  (`let-the-database-bound-what-a-compromised-gateway-can-do`, maintainer, 2026-12-10).
