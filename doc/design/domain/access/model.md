# Access Domain Model

Module: sgc-gateway (`access`). Access admits logins with OpenID tokens through a pluggable identity provider (Keycloak for now) and checks at readiness that the DBA has provided every role and grant the gateway needs; the gateway acts for no one, creates no role, and grants nothing.

Status: token logins and client admission implemented; grant requirements specified, not implemented. The building blocks follow ADR-20 (hexagonal layers) and ADR-42 (jMolecules); use cases coordinate and the rules live in the domain model (ADR-19).

## Building Blocks

* **TokenLogin** (value object): a validated token login of one role, with the token's subject and expiry. Its rule:
  a session of a forwarded token ends at the expiry; a client-secret login is renewable, so its session goes on as long
  as the gateway renews the token before the expiry.
* **PasswordLogins** (value object): what a password means for a role that logs in with tokens, one kind per
  installation (`sgc.gateway.protocol.password-logins`).
* **TokenValidator** and **ClientCredentials** (identity SPI, ADR-61): the identity provider checks a token's
  signature, issuer, and expiry, which can only refuse, and issues a client's token for its ID and secret. The gateway
  finds the provider by its name with `IdentityProviderPlugin`.
* **LoginTimer** (port): the time now and the work at a token's expiry or renewal, on the instance's shared scheduler.
* **TokenLoginAdmitter** (use case): admits a password login of a role that PostgreSQL offers only OAUTHBEARER, and
  tells the protocol session when the session must end.
* **ClientAdmission** (value object): whether the identity provider admits a client's account: `role` admits an
  enabled account that holds `sgc-gateway-client`, `none` admits every login PostgreSQL accepts (ADR-145).
* **RepeatedRefusals** (value object): counts each client's refused logins in a sliding window and tells once per window
  when a client reaches the threshold.
* **ClientAccounts** (identity SPI): looks a client's account up by name, with whether it is enabled and its realm roles.
* **ClientAuthorizer** (use case): admits a password login by its account before it is relayed, and ends the open
  password sessions of an account that may no longer log in, on each instance.
* **RepeatedRefusalAlerter** (use case): warns once a minute about a client refused again and again, and counts it.

See the [glossary](glossary.md) for every term and the [entity model](entity_model_relationship.md) for their relationships.

## Code Mapping

`DomainModelSynchronizationArchitectureTest` compares this table with the code (ADR-18). `PLANNED` rows have no type yet; the issue that adds a type changes its row to `IMPLEMENTED`.

| Model element | Java type | Status | Attributes outside the type |
|---------------|-----------|--------|-----------------------------|
| TokenLogin | `net.skycomposer.sgc.gateway.access.domain.TokenLogin` | IMPLEMENTED | renewal time |
| PasswordLogins | `net.skycomposer.sgc.gateway.access.domain.PasswordLogins` | IMPLEMENTED | the setting's value |
| GrantRequirement | `net.skycomposer.sgc.gateway.access.domain.GrantRequirement` | PLANNED | role, privilege, object |
| TokenValidator | `net.skycomposer.sgc.identity.spi.TokenValidator` | IMPLEMENTED | validate |
| ClientCredentials | `net.skycomposer.sgc.identity.spi.ClientCredentials` | IMPLEMENTED | token for a client ID and secret |
| IdentityProviderPlugin | `net.skycomposer.sgc.identity.spi.IdentityProviderPlugin` | IMPLEMENTED | name, open |
| LoginTimer | `net.skycomposer.sgc.gateway.access.application.port.LoginTimer` | IMPLEMENTED | now, at |
| TokenLoginAdmitter | `net.skycomposer.sgc.gateway.access.application.service.TokenLoginAdmitterUseCase` | IMPLEMENTED | admit |
| ClientAdmission | `net.skycomposer.sgc.gateway.access.domain.ClientAdmission` | IMPLEMENTED | the setting's value |
| RepeatedRefusals | `net.skycomposer.sgc.gateway.access.domain.RepeatedRefusals` | IMPLEMENTED | threshold, window |
| ClientAccounts | `net.skycomposer.sgc.identity.spi.ClientAccounts` | IMPLEMENTED | account |
| ClientAuthorizer | `net.skycomposer.sgc.gateway.access.application.service.ClientAuthorizerUseCase` | IMPLEMENTED | admit a password login, end refused sessions |
| RepeatedRefusalAlerter | `net.skycomposer.sgc.gateway.access.application.service.RepeatedRefusalAlerterUseCase` | IMPLEMENTED | refused |
| GrantSnapshot | `net.skycomposer.sgc.gateway.access.domain.GrantSnapshot` | IMPLEMENTED | the reference, kept by its instance-group entry |
| GrantedWrite | `net.skycomposer.sgc.gateway.access.domain.GrantedWrite` | IMPLEMENTED | the role, which the session gives |
| GrantRefusal | `net.skycomposer.sgc.gateway.access.domain.GrantRefusal` | IMPLEMENTED | none |
| FreshGrantReads | `net.skycomposer.sgc.gateway.access.domain.FreshGrantReads` | IMPLEMENTED | minimum interval |
| GrantSnapshotRefresher | `net.skycomposer.sgc.gateway.access.application.service.GrantSnapshotRefresherUseCase` | IMPLEMENTED | refresh, refusal |
