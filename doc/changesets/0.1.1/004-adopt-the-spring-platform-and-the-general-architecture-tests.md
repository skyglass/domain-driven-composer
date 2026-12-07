# GH-4 Adopt the Spring Platform and the General Architecture Tests

**Milestone:** OS-1

## Goal

Give the gateway, before any domain code, the Spring platform and the architectural guardrails every later issue builds
on, so that each issue's scenarios, domain model, and code are checked from their first line.

## Design (proposed, to be confirmed with the maintainer)

* **Spring Modulith events.** The event publication registry on the configuration database
  (`spring-modulith-events-api`, `-core`, `-jdbc`, `-jackson`): an event published inside a transaction is recorded
  with it and delivered to `@ApplicationModuleListener`s after the commit; incomplete publications are resubmitted on
  restart. The registry's table is created by a Flyway migration of the `ddc` schema. It is the agreed exception to
  ADR-77 and ADR-95 until the generated outbox exists (ADR-134, maintainer 2026-12-07). Every module listener is a
  consumer with a retry policy, a dead-letter channel, and a declared effect (ADR-115 to ADR-118).
* **Module documentation.** `ModularityTest` verifies the application modules and writes the Spring Modulith
  `Documenter` views (the component view, one view per module, and the module canvases) into
  `doc/design/modules/` as PlantUML files (maintainer, 2026-12-07), with the relationships sorted so the committed files change only when the modules do. A
  build fails when the committed views differ from the generated ones.
* **API documentation.** springdoc-openapi with therapi-runtime-javadoc: the OpenAPI descriptions come from the Javadoc
  of the controllers and their models; `@Tag` per resource, `@Operation` and `@ApiResponse` only for what Javadoc cannot
  say. The problem-details schema of every error answer (ADR-48) is published once. This issue has no controller, so
  the check that descriptions come from Javadoc goes to the first issue that adds a controller.
* **General architecture tests**, each traced to its decision, with `allowEmptyShould(true)` only where no code of
  that kind exists yet:
  * `JvmDefaultsArchitectureTest`: no use of the default charset, locale, or time zone (ADR-135);
  * `TimeZoneRulesArchitectureTest`: times are `Instant` or carry a zone; no `LocalDateTime.now()` (ADR-135);
  * `NamingArchitectureTest`: ADR-23 names of types, methods, packages, and properties;
  * `BackgroundWorkArchitectureTest`: background work only on the shared scheduler and executor (ADR-55);
  * `TransactionBoundaryArchitectureTest`: transactions start only in use cases (ADR-19);
  * `IntegrationTestIsolationArchitectureTest`: integration tests isolate by unique names on the shared database
    (ADR-35);
  * `DesignRecordsArchitectureTest`: every ADR and constraint has an ID, a status, and `Needs` once `draft`
    (`constr~architecture-decision-evidence~1`);
  * `InternalTelemetryTest`: no telemetry in scripts, containers, or dependencies (`constr~no-internal-telemetry~1`);
  * `ModularityMetricsTest`: the modularity measures of ADR-54;
  * `SensitiveDataArchitectureTest`: no credential or personal field is logged or put in an exception message
    (ADR-136), with `Canary` in `ddc-test-support`: a planted value that tests search for in the captured output,
    exception messages, and metrics.
* **Tests that check domain or REST code** join the backlog issue that first adds that code: the controller, API model,
  custom method, use-case, command, event-policy, process, channel-adapter, and domain-class tests. Their owners are
  listed in the Tasks.

## Dependencies

* `bootstrap-the-spec-driven-project`

## Demo Slice (Rewind Bank)

None of its own: the guardrails apply to every later slice.

## Acceptance Criteria

* An event published in a committed transaction is delivered once after the commit, and one left incomplete by a crash
  is delivered after a restart (an integration test on the shared database).
* A module listener that fails retries by its policy and then routes the event to its dead-letter channel; a redelivered
  event has its effect once (ADR-115 to ADR-118).
* `ModularityTest` writes the module views, and the build fails when the committed views are out of date.
* `/v3/api-docs` answers and publishes the problem-details schema of the error answers.
* Each general architecture test listed above fails on a deliberately broken fixture class and passes on the product.
* Each decision these tests enforce is `draft` with `Needs` and a test traced to it.

## Tasks

- [x] Add ADR-134 to ADR-136 as `proposed` (done), then promote them to `draft` with their evidence.
- [x] Add the Spring Modulith event modules and the registry migration; write the delivery, resubmission, retry,
      dead-letter, and redelivery tests.
- [x] Add the `Documenter` views to `ModularityTest` and commit them.
- [x] Add springdoc and therapi; document the `/v3/api-docs` and `/swagger-ui` endpoints in the user guide.
- [x] Write the general architecture tests with their fixtures; promote their decisions to `draft`.
- [x] Add the domain and REST tests to the Tasks of their owning issues: the first REST endpoint, the first use case,
      the first domain class (005.1), event policies (010.2), processes (025), and channel adapters (022).
- [x] Run the product discovery review before committing a visible change.
- [x] Run `scripts/local-ci.sh --affected --sonar`; record the acceptance evidence.

## Acceptance Evidence

| Acceptance criterion | Evidence | Status |
|---|---|---|
| An event published in a committed transaction is delivered once after the commit, and one left incomplete by a crash is delivered after a restart | `ModuleEventsIT` on the shared database: `deliversAnEventOnceAfterItsTransactionCommits` (not before the commit, once, on the shared `ddc-task-` executor), `deliversNoEventOfARolledBackTransaction`, and `deliversAnEventLeftIncompleteAfterARestart` (`Slow`, a second gateway delivers a publication left `PROCESSING`); 7 of 7 passed 2026-12-07, traced to `dsn~module-events-in-the-publication-registry~1` | Verified |
| A failing module listener retries by its policy, then routes the event to its dead-letter channel; a redelivered event has its effect once | `ModuleEventsIT`: `retriesAFailingListenerByItsPolicyAndSucceeds` (3 attempts, one effect), `keepsTheEventAsAFailedPublicationAfterTheLastAttemptAndDeliversItWhenResubmitted` (`FAILED` after the last attempt, delivered once on resubmission), `hasTheEffectOfAResentEventOnce`, `hasTheEffectOfARedeliveredEventOnce`; `ProcessedModuleEventsTest`; dead letters and processed marks recorded in ADR-134 (maintainer, 2026-12-07) | Verified |
| `ModularityTest` writes the module views, and the build fails when the committed views are out of date | `ModularityTest.committedModuleViewsMatchTheModules`: the first run wrote `doc/design/modules/` and failed, the second passed; the views are committed | Verified |
| `/v3/api-docs` answers and publishes the problem-details schema of the error answers | `GatewayApplicationIT.publishesTheOpenApiDocumentWithTheProblemDetailsSchema` (200, title, `ProblemDetail`), `OpenApiConfigurationTest`; ADR-157 `draft` with `impl, utest, itest` | Verified |
| Each general architecture test fails on a deliberately broken fixture class and passes on the product | `JvmDefaults`, `TimeZoneRules`, `Naming`, `BackgroundWork`, `TransactionBoundary`, `IntegrationTestIsolation`, `DesignRecords`, `InternalTelemetry`, `ModularityMetrics`, and `SensitiveData` tests each check a fixture under `io.github.skyglass.fixtures` and the production classes; all passed in the scoped check | Verified |
| Each decision these tests enforce is `draft` with `Needs` and a test traced to it | ADR-19, 23, 35, 49, 54, 55, 134, 135, 136, 157 and `constr~architecture-decision-evidence~1` are `draft` with `Needs`; the trace found no defects in 587 items | Verified |

Validation: `scripts/local-ci.sh --affected --sonar` 2026-12-07 (scope code): project files, zizmor, JDK 27 build, verify with
54 unit and architecture tests and 11 integration tests (2 skipped: the isolation fixtures), unit coverage of the 6
changed classes 92.1%, Grype without vulnerabilities; Sonar's 6 findings fixed (one fixture exception's stale path
corrected), recheck 0 issues, 0 hotspots, maintainability at its baseline. GitHub's CI build of PR #5 is green.

## Trace Targets

* dsn~module-events-in-the-publication-registry~1
* dsn~no-jvm-defaults~1
* dsn~no-sensitive-data-in-logs~1
* dsn~naming-conventions~1
* dsn~one-scheduler-one-executor~1
* dsn~use-cases-coordinate~1
* dsn~shared-test-database-container~1
* dsn~no-telemetry~1
* dsn~modularity-measured~1

## Planning Audit

Overall: PASS

Sources read: AGENTS.md, PLAN.md, ADR-19, ADR-23, ADR-35, ADR-49, ADR-54, ADR-55, ADR-77, ADR-95, ADR-115 to ADR-118,
ADR-132 to ADR-136, the completed GH-1, the backlog issues 002, 005.1, 006, 010.2, 011, 022, 025, and the reference
setup the maintainer named; gap review of the merge of GH-1, G1 to G7 confirmed (2026-12-07).

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | each criterion names its test; the trace targets are the decisions the tests enforce | |
| trace-targets-exist | REQUIRED | PASS | ADR-134 to ADR-136 added as `proposed` | |
| dependencies-done | REQUIRED | PASS | GH-1 is complete | |
| open-questions-resolved | REQUIRED | PASS | the registry is the agreed exception (ADR-134); the Javadoc check moves to the first controller | |
| scope-stays-in-bounds | FLAG | PASS | domain and REST tests go to their issues | |
| failure-paths-tested | FLAG | PASS | retry, dead letter, redelivery, and resubmission after a crash are criteria | |
| scales-without-architecture-change | FLAG | PASS | the registry is shared by every instance through the configuration database | |
| events-stay-the-source-of-truth | FLAG | PASS | the registry is Spring's outbox until the generated one replaces it (ADR-134) | |
| built-as-the-gateways-own-client | FLAG | PASS | as above; superseded by 006 | |
