# Access Glossary

The ubiquitous language of the access bounded context (naming: ADR-23). Actors and shared terms are in the [global glossary](../glossary.md).

| Term | Definition |
|---|---|
| Identity provider | The OpenID Connect server that issues tokens, behind the identity SPI (Keycloak for now). |
| Token login | A login with an OpenID access token, which the client gives as its password and the gateway sends to the database with its OAuth method (SASL OAUTHBEARER). |
| Password logins | What a password means for a role that logs in with tokens, one kind per installation: an access token (`postgresql`, the default) or a client secret that the gateway exchanges for the client's token (`client-secret`). |
| Client-secret login | A login whose password is the client's secret: the gateway gets the client's token from the identity provider, with the user as the client ID, and renews it while the session lasts. |
| Token session | A client session that logged in with a token: it ends when its token expires, unless the gateway renews the token of a client-secret login. |
| Subject mapping | The DBA's mapping of an OpenID subject to one database role. |
| Readiness check | The check of an instance, before it serves clients, that every role and grant it needs exists. |
