# Access Domain Model

Module: ddc-gateway (`access`). Access admits logins with OpenID tokens through a pluggable identity provider (Keycloak for now) and checks at readiness that the DBA has provided every role and grant the gateway needs; the gateway acts for no one, creates no role, and grants nothing.

Status: token logins implemented; grant requirements specified, not implemented. The building blocks follow ADR-20 (hexagonal layers) and ADR-42 (jMolecules); use cases coordinate and the rules live in the domain model (ADR-19).

## Building Blocks

* **TokenLogin** (value object): a validated token login of one role, with the token's subject and expiry. Its rule:
  a session of a forwarded token ends at the expiry; a client-secret login is renewable, so its session goes on as long
  as the gateway renews the token before the expiry.
* **PasswordLogins** (value object): what a password means for a role that logs in with tokens, one kind per
  installation (`ddc.gateway.protocol.password-logins`).
* **TokenValidator** and **ClientCredentials** (identity SPI, ADR-61): the identity provider checks a token's
  signature, issuer, and expiry, which can only refuse, and issues a client's token for its ID and secret. The gateway
  finds the provider by its name with `IdentityProviderPlugin`.
* **LoginTimer** (port): the time now and the work at a token's expiry or renewal, on the instance's shared scheduler.
* **TokenLoginAdmitter** (use case): admits a password login of a role that PostgreSQL offers only OAUTHBEARER, and
  tells the protocol session when the session must end.

See the [glossary](glossary.md) for every term and the [entity model](entity_model_relationship.md) for their relationships.

## Code Mapping

`DomainModelSynchronizationArchitectureTest` compares this table with the code (ADR-18). `PLANNED` rows have no type yet; the issue that adds a type changes its row to `IMPLEMENTED`.

| Model element | Java type | Status | Attributes outside the type |
|---------------|-----------|--------|-----------------------------|
| TokenLogin | `io.github.skyglass.ddc.gateway.access.domain.TokenLogin` | IMPLEMENTED | renewal time |
| PasswordLogins | `io.github.skyglass.ddc.gateway.access.domain.PasswordLogins` | IMPLEMENTED | the setting's value |
| GrantRequirement | `io.github.skyglass.ddc.gateway.access.domain.GrantRequirement` | PLANNED | role, privilege, object |
| TokenValidator | `io.github.skyglass.ddc.identity.spi.TokenValidator` | IMPLEMENTED | validate |
| ClientCredentials | `io.github.skyglass.ddc.identity.spi.ClientCredentials` | IMPLEMENTED | token for a client ID and secret |
| IdentityProviderPlugin | `io.github.skyglass.ddc.identity.spi.IdentityProviderPlugin` | IMPLEMENTED | name, open |
| LoginTimer | `io.github.skyglass.ddc.gateway.access.application.port.LoginTimer` | IMPLEMENTED | now, at |
| TokenLoginAdmitter | `io.github.skyglass.ddc.gateway.access.application.service.TokenLoginAdmitterUseCase` | IMPLEMENTED | admit |
