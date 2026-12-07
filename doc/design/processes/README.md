# Business Processes

The global business processes (ADR-33). Each references the use cases of the bounded contexts it runs, has one persona scenario in [End-to-End Testing Scenarios](../../end_to_end_testing_scenarios.md) (ADR-31), and is an OpenFastTrace item (`bp~`, ADR-10). The milestones are the [orientation scenarios](orientation_scenarios.md) (ADR-30).

## The First Event Reaches Every Database

`bp~build-and-run-an-event-sourced-application~1`

Milestone: OS-1. The DBA prepares a reference and a subscriber database and the administrator registers a replicable schema; a developer annotates the aggregates of an application, builds it, and the application saves and loads its aggregates through the gateway as events and state in its own database, while a second client sends event-sourcing messages the gateway translates into the same SQL; every transaction reaches the subscriber in commit order, verified by its chained checksum, and a direct write to the subscriber is detected; a consumer receives the events of a channel, an analyst queries the state now and as of a time with SQL, the domain model evolves without breaking older clients, and a wrong event is corrected by rewinding and replaying.

Status: proposed

Needs: uc

## Survive an Outage of the Reference Database

`bp~survive-an-outage-of-the-reference-database~1`

Milestone: OS-2. When the reference is down for longer than configured, the most advanced subscriber becomes the reference and clients keep working through the gateway.

Status: proposed

Needs: uc
