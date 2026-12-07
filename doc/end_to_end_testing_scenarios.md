# End-to-End Testing Scenarios

Every global process of [doc/design/processes](design/processes/README.md) has one persona scenario here, and every
scenario has a test in `EndToEndScenariosIT`, tagged `pending` until it is implemented (ADR-31,
`maintain-end-to-end-scenarios`). The personas act only through what a real user has: the database protocol with
their own logins, the admin REST API, the build of their application, Keycloak, and SQL.

## Personas

Priya and Marco (developers), Ben (analyst), Carl (channel consumer), Dana (DBA), and Ada (administrator); see the
[orientation scenarios](design/processes/orientation_scenarios.md#who-appears-in-the-stories).

## E2E-1: The First Event Reaches Every Database

Process: `bp~build-and-run-an-event-sourced-application~1`. Deployment: Docker Compose with Keycloak, the gateway,
`pg-config`, `pg-reference`, and `pg-replica`. Test: `EndToEndScenariosIT#theFirstEventReachesEveryDatabase`
(pending).

The test follows the nine steps of OS-1 as Dana, Ada, Priya, Marco, Carl, and Ben, with Rewind Bank. It checks on each database, with SQL,
that the events, the state, and the checksums are the same, and that the `INSERT` of the Java client ran on
`pg-reference` under the client's own role while Ben's read-only role was refused by PostgreSQL.

## E2E-2: Survive an Outage of the Reference Database

Process: `bp~survive-an-outage-of-the-reference-database~1`. Deployment: as E2E-1, with two gateway instances. Test:
`EndToEndScenariosIT#surviveAnOutageOfTheReferenceDatabase` (pending).
