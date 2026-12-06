# Bootstrap the Spec-Driven Project

**Milestone:** OS-1

## Goal

Give the project its working method before any feature: the skills, the document layout, the Maven modules, the scripts, the Daily CI, and the architecture tests that keep documents, trace, and code the same.

## Design (proposed, to be confirmed with the maintainer)

* The skeleton exists: `AGENTS.md`, `.claude/skills/`, the document layout, the eleven Maven modules (ADR-1), the scripts, `daily-ci.yml` (ADR-34), and `ModularityTest` (ADR-4).
* Add the architecture tests of the developer guide's table that need no feature code: `HexagonalArchitectureTest`, `DatabaseNeutralityArchitectureTest`, `SpecificationLayoutTest`, `WorkflowArchitectureTest`, `ActorProcessUseCaseArchitectureTest`, `EndToEndScenarioArchitectureTest`, `DomainModelSynchronizationArchitectureTest`, `StaticStateArchitectureTest`, `JMoleculesArchitectureTest`, `C4CodeViewArchitectureTest`, each promoting its ADR to `draft`.
* Add the JaCoCo aggregate reports in `ddc-gateway` that `scripts/check-coverage.sh` reads (`jacoco-unit-tests`, `jacoco-integration-tests`), the dependency analysis and the copy-paste check of ADR-2, and the C1-C2 views in `doc/design/c4/` (ADR-36).
* Run `scripts/local-ci.sh --affected` and `scripts/sonar-local.sh` once green, so every later issue starts from a working check.

## Dependencies

* none

## Demo Slice (Rewind Bank)

The Rewind Bank specification exists with every scenario `@pending`; the trace links it.

## Acceptance Criteria

* `./mvnw verify` passes with the trace and every listed architecture test.
* `scripts/local-ci.sh --affected` passes on a documentation-only change and on a code change.
* Each enforced ADR is `draft` with `Needs: utest` and a test traced to it.
* The demo slice works at its test level, and its scenarios are no longer `@pending`.

## Tasks

- [ ] Add the architecture tests and their ADR promotions.
- [ ] Add the JaCoCo aggregate reports and the ADR-2 checks.
- [ ] Add the C4 context and container views.
- [ ] Run the scoped check and Sonar; record the step times in the developer guide.
- [ ] Run the product discovery review before committing a visible change.
- [ ] Run `scripts/local-ci.sh --affected --sonar`; record the acceptance evidence.

## Trace Targets

* dsn~hexagonal-layers~1
* dsn~database-plugins-behind-spi~1
* dsn~specifications-filed-by-feature-requirement-use-case~1
* dsn~planning-audit-before-code~1
* dsn~domain-model-documents-match-code~1
* dsn~c4-diagrams-as-evidence~1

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
