---
name: generate-the-event-and-state-tables
description: Generate the tables of a domain schema in the dialect of the database plugin - the append-only, time-series event table that is the only source of truth, the relational state tables with their validity periods derived from it, the outbox, and their migration - and prove that the state equals a replay of the events. Step 4 of regenerate-the-domain-model; also run alone when a schema changed.
---

# Generate the event and state tables

The fourth step of `regenerate-the-domain-model`. Input: the domain schema (step 3). Output: the migration the
application sends through the gateway as ordinary SQL (ADR-72).

## Generate

* **Event table** per aggregate (`<aggregate>_event`): append-only, partitioned by time, one row per event with stream,
  version, event type and version, payload, metadata, and recorded time; the only source of truth
  (`constr~event-sourcing-integrity~1`).
* **State tables** (`<aggregate>_state`): one typed column per domain field, written in the same transaction as the
  events, with the validity period of every state for queries as of a time; history and entity tables and typed event
  views where the context needs them (`generate-current-history-and-entity-tables-and-typed-event-views`).
* **Outbox** for the channels, in the same transaction (ADR-171).
* The SQL comes from the plugin's `SqlDialect`; nothing outside a provider names a database
  (`constr~database-neutral-core~1`).

Until the generator exists (`generate-the-event-state-and-outbox-tables-in-the-dialect-of-a-plugin`), this step reports
the tables the schema needs and stops.

## Rules

* A migration only adds: a new column has a default, a new table is empty; a removed element is contracted only in a later
  release, after `upgrade-a-deployed-domain-model` moved every reader away from it.
* Every state table is derived: a test rebuilds it by replaying the event table and compares (ADR-95).

## Agents

* **Agents only with permission (maintainer, 2026-12-13):** never start a subagent or parallel agents on your own; ask the maintainer each time and start one only after an explicit yes. Do the work yourself otherwise.
