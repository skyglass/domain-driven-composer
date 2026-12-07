# Plan

## Milestones

* **OS-1, the first event reaches every database** (`doc/design/processes/orientation_scenarios.md`). It includes:
  * the composer: annotations, the model generated from the specification, generated repositories and DDL, strict
    event sourcing, replay, and raw-SQL queries;
  * the gateway: pass-through with the client's own login and token logins, its own event-sourced configuration,
    message translation, channels, and replication to a subscriber with chained checksums;
  * evolution without breaking changes, and corrections by rewind and replay;
  * Rewind Bank end to end.
* **OS-2, survive an outage of the reference database.** Several instances, the promotion of a subscriber,
  snapshots, and partition maintenance.
* **OS-3.** Extension syntax in the gateway (`AS OF TIMESTAMP`, `FROM STREAM`).

## How the work is driven

Rewind Bank (`doc/demo/rewind-bank/`) is the driving example: every OS-1 issue has a `## Demo Slice` that must work at
its test level (`doc/design/testing_strategy.md`). The OS-1 story ends with dead letters and travel back in time.

## Delivery sequence

**Next issue:** `adopt-the-spring-platform-and-the-general-architecture-tests`

Done: GH-1 `bootstrap-the-spec-driven-project` (skills, document layout, Maven modules, scripts, Daily CI,
the architecture tests, the gateway on Jetty with HTTP/2, and the specification and backlog of OS-1).

Planned, in order: [`doc/backlog/`](doc/backlog/) `001` to `025` with their dotted issues for OS-1, then `026` to `030`.
