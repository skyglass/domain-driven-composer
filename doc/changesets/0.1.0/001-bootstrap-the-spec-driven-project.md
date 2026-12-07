# GH-1 Bootstrap the Spec-Driven Project

**Milestone:** OS-1

## Goal

Give the project its working method before any feature: the skills, the document layout, the Maven modules, the scripts, the Daily CI, and the architecture tests that keep documents, trace, and code the same.

## Design (proposed, to be confirmed with the maintainer)

* The skeleton exists: `AGENTS.md`, `.claude/skills/`, the document layout, the eleven Maven modules (ADR-1), the scripts, `daily-ci.yml` (ADR-34), and `ModularityTest` (ADR-4).
* Add the architecture tests that guard what exists now, each promoting its ADR to `draft`: `SpecificationLayoutTest` (ADR-9; it also parses every `.feature` file with the Gherkin parser), `WorkflowArchitectureTest` (ADR-12, ADR-13), `DatabaseNeutralityArchitectureTest` (ADR-56), `StaticStateArchitectureTest` (ADR-51), and `C4ArchitectureDocumentationTest` (ADR-36). The other tests of the developer guide's table come with the first issue that creates what they check.
* Add `GatewayApplicationIT`: the gateway starts against the shared PostgreSQL container and reports ready; it is the smoke set until `AggregateTransactionIT` joins it with `save-and-load-an-aggregate-with-a-generated-repository`. `SharedTestDatabase` starts here as start-or-reuse of one container; `share-one-postgresql-container-across-test-jvms` makes it safe across test JVMs.
* Add the JaCoCo aggregate reports in `ddc-gateway` that `scripts/check-coverage.sh` reads (`jacoco-unit-tests`, `jacoco-integration-tests`), the dependency analysis and the copy-paste check of ADR-2, and the C1-C2 views in `doc/design/c4/` (ADR-36).
* Run `scripts/local-ci.sh --affected` and `scripts/sonar-local.sh` once green, so every later issue starts from a working check.

## Dependencies

* none

## Demo Slice (Rewind Bank)

The Rewind Bank specification exists with every scenario `@pending`; the trace links it.

## Acceptance Criteria

* `./mvnw verify` passes with the trace and every listed architecture test.
* `scripts/local-ci.sh --affected` passes on a documentation-only change and on a code change, with `GatewayApplicationIT` as its smoke test.
* Each enforced ADR is `draft` with `Needs: utest` and a test traced to it.
* Every `.feature` file parses as Gherkin.
* The demo slice's documents or generated artifacts exist and are traced.

## Tasks

- [x] Add the architecture tests and their ADR promotions.
- [x] Add `SharedTestDatabase` (start or reuse) and `GatewayApplicationIT`.
- [x] Add the JaCoCo aggregate reports and the ADR-2 checks.
- [x] Add the C4 context and container views.
- [x] Run the scoped check and Sonar; record the step times in the developer guide.
- [x] Run the product discovery review before committing a visible change.
- [x] Run `scripts/local-ci.sh --affected --sonar`; record the acceptance evidence.

## Acceptance Evidence

| Acceptance criterion | Evidence | Status |
|---|---|---|
| `./mvnw verify` passes with the trace and every listed architecture test | `./mvnw verify` 2026-12-07: 17 unit and architecture tests (`ModularityTest`, `C4ArchitectureDocumentationTest`, `DatabaseNeutralityArchitectureTest`, `SpecificationLayoutTest`, `StaticStateArchitectureTest`, `WorkflowArchitectureTest`, the Jetty configuration tests), 2 integration tests, trace of 512 items with 0 defects | Verified |
| `scripts/local-ci.sh --affected` passes on a documentation-only change and on a code change, with `GatewayApplicationIT` as its smoke test | `affected-tests.py` selects scope `docs` (architecture and layout tests, no integration tests) for a change to `doc/developer_guide.md`, and scope `code` with `GatewayApplicationIT` for this branch; the scoped check passed with lint, JDK 27, verify, coverage (2 changed classes, 100%), Grype (0 vulnerabilities), and Sonar (0 issues, 0 hotspots) | Verified |
| Each enforced ADR is `draft` with `Needs: utest` and a test traced to it | ADR-9, ADR-12, ADR-13, ADR-36, ADR-51, ADR-56 are `draft` with `Needs: utest`, each covered by a `[utest -> dsn~...]` tag; ADR-132 also with `impl` and `itest`; the trace reports no defect | Verified |
| Every `.feature` file parses as Gherkin | `SpecificationLayoutTest.everyFeatureFileIsValidGherkin` parses every `.feature` file under `doc/` | Verified |
| The demo slice's documents or generated artifacts exist and are traced | the Rewind Bank specification: 24 feature files under `doc/`, every scenario `@pending`, linked in the trace with no defect | Verified |

## Trace Targets

* dsn~database-plugins-behind-spi~1
* dsn~specifications-filed-by-feature-requirement-use-case~1
* dsn~planning-audit-before-code~1
* dsn~acceptance-evidence~1
* dsn~no-static-mutable-state~1
* dsn~c4-diagrams-as-evidence~1
* dsn~web-server-jetty-behind-traefik~1

## Planning Audit

Overall: PASS

Sources read: AGENTS.md, PLAN.md, doc/developer_guide.md, doc/design_index.md, doc/design/architecture_decisions.md,
doc/design/constraints.md, doc/design/testing_strategy.md, doc/design/building_block_view.md,
doc/design/context_and_scope.md, doc/demo/rewind-bank/README.md, the gap review of GH-1 (G1 to G4, confirmed)

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | each criterion names a test or a check | |
| trace-targets-exist | REQUIRED | PASS | the six `dsn` items exist in architecture_decisions.md | |
| dependencies-done | REQUIRED | PASS | no dependencies | |
| open-questions-resolved | REQUIRED | PASS | open_issues.md is empty; G1 to G4 confirmed | |
| scope-stays-in-bounds | FLAG | PASS | tests without anything to check moved to later issues (G2) | |
| failure-paths-tested | FLAG | PASS | no integration point is added; the tests fail on broken layout, audit, neutrality, or Gherkin | |
| scales-without-architecture-change | FLAG | PASS | no runtime state is added | |
| events-stay-the-source-of-truth | FLAG | PASS | no state is added | |
| built-as-the-gateways-own-client | FLAG | PASS | no state or lifecycle is added | |
