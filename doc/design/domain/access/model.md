# Access Domain Model

Module: ddc-gateway (`access`). Access admits logins with OpenID tokens through a pluggable identity provider (Keycloak for now) and checks at readiness that the DBA has provided every role and grant the gateway needs; the gateway acts for no one, creates no role, and grants nothing.

Status: specified, not implemented. The building blocks follow ADR-20 (hexagonal layers) and ADR-42 (jMolecules); use cases coordinate and the rules live in the domain model (ADR-19).

## Building Blocks

See the [glossary](glossary.md) for every term and the [entity model](entity_model_relationship.md) for their relationships.

## Code Mapping

`DomainModelSynchronizationArchitectureTest` compares this table with the code (ADR-18). `PLANNED` rows have no type yet; the issue that adds a type changes its row to `IMPLEMENTED`.

| Model element | Java type | Status | Attributes outside the type |
|---------------|-----------|--------|-----------------------------|
| TokenLogin | `io.github.skyglass.ddc.gateway.access.domain.TokenLogin` | PLANNED | subject, audience, expiry |
| GrantRequirement | `io.github.skyglass.ddc.gateway.access.domain.GrantRequirement` | PLANNED | role, privilege, object |
| TokenValidator | `io.github.skyglass.ddc.identity.spi.TokenValidator` | PLANNED | validate |
