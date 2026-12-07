# Access Glossary

The ubiquitous language of the access bounded context (naming: ADR-23). Actors and shared terms are in the [global glossary](../glossary.md).

| Term | Definition |
|---|---|
| Identity provider | The OpenID Connect server that issues tokens, behind the identity SPI (Keycloak for now). |
| Token login | A login with an OpenID access token, through the database protocol's OAuth method (SASL OAUTHBEARER) or, for older drivers, as the password. |
| Subject mapping | The DBA's mapping of an OpenID subject to one database role. |
| Readiness check | The check of an instance, before it serves clients, that every role and grant it needs exists. |
