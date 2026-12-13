# Design

This architecture follows a lightweight arc42 structure. The requirements are authoritative in
[System Requirements](system_requirements.md); this index explains how the modules realize them.

## Structure

* [Constraints](design/constraints.md)
* [Context and Scope](design/context_and_scope.md)
* [Solution Strategy](design/solution_strategy.md)
* [Building Block View](design/building_block_view.md)
* [Runtime View](design/runtime_view.md)
* [Event API](design/event_api.md): every event, its listeners, and their guarantee (ADR-53)
* [Deployment View](design/deployment_view.md)
* [C4 Architecture Views](design/c4/README.md)
* [Crosscutting Concepts](design/crosscutting_concepts.md)
* [Testing Strategy](design/testing_strategy.md): test levels, event-sourcing test patterns, Rewind Bank as the
  driving example
* [Architecture Decisions](design/architecture_decisions.md)
* [API Style Guide](design/api_style_guide.md) (ADR-24)
* [Quality Requirements](design/quality_requirements.md)
* [Security Considerations](design/security_considerations.md): threats, controls, and mitigations per area
* [Risks and Technical Debt](design/risks_and_technical_debt.md)
* [Domain Model and Specifications](design/domain/README.md), with the [context map](design/domain/context_map.md)
* [Rewind Bank](demo/rewind-bank/README.md), the demo and driving example
* [Business Processes](design/processes/README.md) and [Orientation Scenarios](design/processes/orientation_scenarios.md)
* [End-to-End Testing Scenarios](end_to_end_testing_scenarios.md)
* [Assumptions](design/assumptions.md)
* [PostgreSQL Database Issues](design/postgresql_database_issues.md): what each supported database really does, with steps to reproduce
* [Open Issues](design/open_issues.md) and [Resolved Issues](design/resolved_issues.md)

## Specifications

Executable Gherkin, one `scenarios.feature` per requirement and use case, in
`<context>/requirements/<requirement>/<use-case>/` (ADR-9).
