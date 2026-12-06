# Composition Use Cases

The use cases of the composition bounded context ([model](model.md)), with their actors. Their Gherkin scenarios are filed under the requirements they prove, listed in the [feature](feature.md); how they connect to the other contexts is in the global [Use Cases](../use_cases.md).

| Bounded context (module) | Activity | Use case | Actor |
|---|---|---|---|
| [Composition](model.md) (`composer`) | `build` | `domain-schema-compiler` | Developer |
| [Composition](model.md) (`composer`) | `build` | `aggregate-model-generator` | Developer |
| [Composition](model.md) (`composer`) | `build` | `aggregate-table-generator` | Developer |
| [Composition](model.md) (`composer`) | `persistence` | `event-history-guard` | Client application, DBA |
| [Composition](model.md) (`composer`) | `persistence` | `state-rebuilder` | Client application, Administrator |
| [Composition](model.md) (`composer`) | `persistence` | `aggregate-saver` | Client application |
| [Composition](model.md) (`composer`) | `persistence` | `aggregate-loader` | Client application |
| [Composition](model.md) (`composer`) | `persistence` | `event-source-recorder` | Client application, Analyst |
| [Composition](model.md) (`composer`) | `persistence` | `aggregate-linker` | Client application, Analyst |
| [Composition](model.md) (`composer`) | `persistence` | `link-effectivity-tracker` | Client application, Analyst |
| [Composition](model.md) (`composer`) | `analysis` | `point-in-time-table-builder` | Analyst, Service instance |
| [Composition](model.md) (`composer`) | `persistence` | `repository-query-runner` | Client application |
| [Composition](model.md) (`composer`) | `processing` | `event-processor-replayer` | Client application |
| [Composition](model.md) (`composer`) | `analysis` | `aggregate-state-reader` | Analyst |
| [Composition](model.md) (`composer`) | `delivery` | `channel-event-publisher` | Client application, Channel consumer |
| [Composition](model.md) (`composer`) | `build` | `domain-schema-evolution-checker` | Developer |
| [Composition](model.md) (`composer`) | `persistence` | `event-upcaster` | Client application |
| [Composition](model.md) (`composer`) | `processing` | `process-manager-runner` | Client application, Service instance |
| [Composition](model.md) (`composer`) | `processing` | `replay-guard` | Client application |
| [Composition](model.md) (`composer`) | `persistence` | `parallel-writer` | Client application, Service instance |
| [Composition](model.md) (`composer`) | `processing` | `consumer-group-coordinator` | Client application, Service instance |
| [Composition](model.md) (`composer`) | `analysis` | `read-model-generator` | Client application, Analyst |
| [Composition](model.md) (`composer`) | `persistence` | `snapshotter` | Client application, Service instance |
| [Composition](model.md) (`composer`) | `processing` | `actor-host` | Client application, Service instance |
| [Composition](model.md) (`composer`) | `processing` | `deadline-scheduler` | Client application, Service instance |
| [Composition](model.md) (`composer`) | `processing` | `dead-letter-router` | Client application, Administrator, Service instance |
| [Composition](model.md) (`composer`) | `processing` | `idempotency-guard` | Client application, Service instance |
| [Composition](model.md) (`composer`) | `processing` | `event-accountant` | Administrator, Service instance |
| [Composition](model.md) (`composer`) | `processing` | `actor-compiler` | Client application |
| [Composition](model.md) (`composer`) | `persistence` | `dead-letter-keeper` | Client application, Administrator, Analyst |
| [Composition](model.md) (`composer`) | `persistence` | `event-corrector` | Client application |

## Use Case Items

Every use case is an OpenFastTrace item (`uc~`, ADR-10): it covers the process that runs it and its actors, and its scenarios cover it together with the requirement they prove.

### domain-schema-compiler

`uc~composition.domain-schema-compiler~1`

Status: proposed

Covers:
- `bp~build-and-run-an-event-sourced-application~1`
- `act~developer~1`

Needs: scn

### aggregate-model-generator

`uc~composition.aggregate-model-generator~1`

Status: proposed

Covers:
- `bp~build-and-run-an-event-sourced-application~1`
- `act~developer~1`

Needs: scn

### aggregate-table-generator

`uc~composition.aggregate-table-generator~1`

Status: proposed

Covers:
- `bp~build-and-run-an-event-sourced-application~1`
- `act~developer~1`

Needs: scn

### event-history-guard

`uc~composition.event-history-guard~1`

Status: proposed

Covers:
- `bp~build-and-run-an-event-sourced-application~1`
- `act~client-application~1`
- `act~dba~1`

Needs: scn

### state-rebuilder

`uc~composition.state-rebuilder~1`

Status: proposed

Covers:
- `bp~build-and-run-an-event-sourced-application~1`
- `act~client-application~1`
- `act~administrator~1`

Needs: scn

### aggregate-saver

`uc~composition.aggregate-saver~1`

Status: proposed

Covers:
- `bp~build-and-run-an-event-sourced-application~1`
- `act~client-application~1`

Needs: scn

### aggregate-loader

`uc~composition.aggregate-loader~1`

Status: proposed

Covers:
- `bp~build-and-run-an-event-sourced-application~1`
- `act~client-application~1`

Needs: scn

### event-source-recorder

`uc~composition.event-source-recorder~1`

Status: proposed

Covers:
- `bp~build-and-run-an-event-sourced-application~1`
- `act~client-application~1`
- `act~analyst~1`

Needs: scn

### aggregate-linker

`uc~composition.aggregate-linker~1`

Status: proposed

Covers:
- `bp~build-and-run-an-event-sourced-application~1`
- `act~client-application~1`
- `act~analyst~1`

Needs: scn

### link-effectivity-tracker

`uc~composition.link-effectivity-tracker~1`

Status: proposed

Covers:
- `bp~build-and-run-an-event-sourced-application~1`
- `act~client-application~1`
- `act~analyst~1`

Needs: scn

### point-in-time-table-builder

`uc~composition.point-in-time-table-builder~1`

Status: proposed

Covers:
- `bp~build-and-run-an-event-sourced-application~1`
- `act~analyst~1`
- `act~service-instance~1`

Needs: scn

### repository-query-runner

`uc~composition.repository-query-runner~1`

Status: proposed

Covers:
- `bp~build-and-run-an-event-sourced-application~1`
- `act~client-application~1`

Needs: scn

### event-processor-replayer

`uc~composition.event-processor-replayer~1`

Status: proposed

Covers:
- `bp~build-and-run-an-event-sourced-application~1`
- `act~client-application~1`

Needs: scn

### aggregate-state-reader

`uc~composition.aggregate-state-reader~1`

Status: proposed

Covers:
- `bp~build-and-run-an-event-sourced-application~1`
- `act~analyst~1`

Needs: scn

### channel-event-publisher

`uc~composition.channel-event-publisher~1`

Status: proposed

Covers:
- `bp~build-and-run-an-event-sourced-application~1`
- `act~client-application~1`
- `act~channel-consumer~1`

Needs: scn

### domain-schema-evolution-checker

`uc~composition.domain-schema-evolution-checker~1`

Status: proposed

Covers:
- `bp~build-and-run-an-event-sourced-application~1`
- `act~developer~1`

Needs: scn

### event-upcaster

`uc~composition.event-upcaster~1`

Status: proposed

Covers:
- `bp~build-and-run-an-event-sourced-application~1`
- `act~client-application~1`

Needs: scn

### process-manager-runner

`uc~composition.process-manager-runner~1`

Status: proposed

Covers:
- `bp~build-and-run-an-event-sourced-application~1`
- `act~client-application~1`
- `act~service-instance~1`

Needs: scn

### replay-guard

`uc~composition.replay-guard~1`

Status: proposed

Covers:
- `bp~build-and-run-an-event-sourced-application~1`
- `act~client-application~1`

Needs: scn

### parallel-writer

`uc~composition.parallel-writer~1`

Status: proposed

Covers:
- `bp~build-and-run-an-event-sourced-application~1`
- `act~client-application~1`
- `act~service-instance~1`

Needs: scn

### consumer-group-coordinator

`uc~composition.consumer-group-coordinator~1`

Status: proposed

Covers:
- `bp~build-and-run-an-event-sourced-application~1`
- `act~client-application~1`
- `act~service-instance~1`

Needs: scn

### read-model-generator

`uc~composition.read-model-generator~1`

Status: proposed

Covers:
- `bp~build-and-run-an-event-sourced-application~1`
- `act~client-application~1`
- `act~analyst~1`

Needs: scn

### snapshotter

`uc~composition.snapshotter~1`

Status: proposed

Covers:
- `bp~build-and-run-an-event-sourced-application~1`
- `act~client-application~1`
- `act~service-instance~1`

Needs: scn

### actor-host

`uc~composition.actor-host~1`

Status: proposed

Covers:
- `bp~build-and-run-an-event-sourced-application~1`
- `act~client-application~1`
- `act~service-instance~1`

Needs: scn

### deadline-scheduler

`uc~composition.deadline-scheduler~1`

Status: proposed

Covers:
- `bp~build-and-run-an-event-sourced-application~1`
- `act~client-application~1`
- `act~service-instance~1`

Needs: scn

### dead-letter-router

`uc~composition.dead-letter-router~1`

Status: proposed

Covers:
- `bp~build-and-run-an-event-sourced-application~1`
- `act~client-application~1`
- `act~administrator~1`
- `act~service-instance~1`

Needs: scn

### idempotency-guard

`uc~composition.idempotency-guard~1`

Status: proposed

Covers:
- `bp~build-and-run-an-event-sourced-application~1`
- `act~client-application~1`
- `act~service-instance~1`

Needs: scn

### event-accountant

`uc~composition.event-accountant~1`

Status: proposed

Covers:
- `bp~build-and-run-an-event-sourced-application~1`
- `act~administrator~1`
- `act~service-instance~1`

Needs: scn

### actor-compiler

`uc~composition.actor-compiler~1`

Status: proposed

Covers:
- `bp~build-and-run-an-event-sourced-application~1`
- `act~client-application~1`

Needs: scn

### dead-letter-keeper

`uc~composition.dead-letter-keeper~1`

Status: proposed

Covers:
- `bp~build-and-run-an-event-sourced-application~1`
- `act~client-application~1`
- `act~administrator~1`
- `act~analyst~1`

Needs: scn

### event-corrector

`uc~composition.event-corrector~1`

Status: proposed

Covers:
- `bp~build-and-run-an-event-sourced-application~1`
- `act~client-application~1`

Needs: scn
