# Build Messages with Error Codes and Mitigations

**Milestone:** OS-1

## Goal

Give every message of the product a stable code and a mitigation from the first feature on.

## Design (proposed, to be confirmed with the maintainer)

* `ddc-errors`: `ErrorMessage.error("E-COMP-1").message(...).mitigation(...)`, with parameters quoted consistently.
* `error_code_config.yml` names each module's prefix (`COMP`, `SPI`, `PG`, `IDP`, `GW`, ...) and highest index.
* `ErrorCatalogTest` finds every code in the sources and checks it against the file and for duplicates.

## Dependencies

* `bootstrap-the-spec-driven-project`

## Demo Slice (Rewind Bank)

`E-DEMO-1` (overdraw), `E-DEMO-2` (non-positive amount), and `E-DEMO-3` (same source and target) exist with mitigations.

## Acceptance Criteria

* A message without a mitigation cannot be built.
* A duplicate or unregistered code fails `ErrorCatalogTest`.
* The demo slice's documents or generated artifacts exist and are traced.

## Tasks

- [ ] Write the builder, the catalog file, and the test.
- [ ] Promote ADR-48 to `draft`.
- [ ] Give every message written before this issue its error code and mitigation: the background-job and purge
      messages and the charset startup check of `register-background-jobs-and-purge-old-records` (maintainer, 2026-12-07).
- [ ] Run the product discovery review before committing a visible change.
- [ ] Run `scripts/local-ci.sh --affected --sonar`; record the acceptance evidence.

## Trace Targets

* dsn~error-codes-with-mitigations~1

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
