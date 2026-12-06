# Run the First Orientation Scenario with Rewind Bank

**Milestone:** OS-1

## Goal

Run the whole OS-1 story of Rewind Bank, grown slice by slice since `prove-rewind-banks-rules-with-given-when-then-scenarios`, as one end-to-end scenario through the gateway on a reference and a subscriber PostgreSQL database, with replication, travel back in time, replay, a detected direct write, a correction that replays every later event, and evolution.

## Design (proposed, to be confirmed with the maintainer)

* `ddc-demo`: the slices already built from `doc/demo/rewind-bank/`; this issue adds `bank-app` with its `CommandGateway`, repositories, raw-SQL queries, and the `account-summary` processor, `payments-feed` sending messages, and `statement-worker` on channel `ledger`.
* A Docker Compose file with Keycloak, the gateway, `bank-app` with `replicas: 3`, CloudBeaver with the product's JDBC driver, `pg-config`, `pg-reference`, and `pg-replica`, and the user guide's DBA setup SQL.
* `EndToEndScenariosIT#theFirstEventReachesEveryDatabase` runs the nine steps of OS-1 (`maintain-end-to-end-scenarios`), and the user guide gets a ten-minute path per persona, ending with the correction of Anna's deposit.

## Dependencies

* `measure-the-gateways-throughput-against-direct-connections`
* `park-events-that-a-correction-cannot-replay`
* `schedule-durable-deadlines`
* `coordinate-client-actors-through-the-gateway`

## Demo Slice (Rewind Bank)

E2E-1: the whole story on Docker Compose.

## Acceptance Criteria

* E2E-1 passes on the Compose environment.
* Every OS-1 requirement is `draft` with green scenarios.
* The demo slice works at its test level, and its scenarios are no longer `@pending`.

## Tasks

- [ ] Specify and write Rewind Bank, the Compose file, and the end-to-end test.
- [ ] Write the user guide's ten-minute paths.
- [ ] Run the product discovery review before committing a visible change.
- [ ] Run `scripts/local-ci.sh --affected --sonar`; record the acceptance evidence.

## Trace Targets

* bp~build-and-run-an-event-sourced-application~1

## Planning Audit

Overall: PENDING

Sources read: none yet; the first workflow step of this issue completes the audit.

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PENDING | | |
| trace-targets-exist | REQUIRED | PENDING | | |
| dependencies-done | REQUIRED | PENDING | | |
| open-questions-resolved | REQUIRED | PENDING | | |
| scope-stays-in-bounds | FLAG | PENDING | | |
| failure-paths-tested | FLAG | PENDING | | |
| scales-without-architecture-change | FLAG | PENDING | | |
| events-stay-the-source-of-truth | FLAG | PENDING | | |
| built-as-the-gateways-own-client | FLAG | PENDING | | |
