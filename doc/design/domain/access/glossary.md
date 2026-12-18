# Access Glossary

The ubiquitous language of the access bounded context (naming: ADR-23). Actors and shared terms are in the [global glossary](../glossary.md).

| Term | Definition |
|---|---|
| Identity provider | The OpenID Connect server that issues tokens, behind the identity SPI (Keycloak for now). |
| Token login | A login with an OpenID access token, which the client gives as its password and the gateway sends to the database with its OAuth method (SASL OAUTHBEARER). |
| Refresh-token login | A token login with a person's refresh token instead of an access token: the gateway exchanges it at the identity provider for her own access token, renews that token with the newest refresh token before its expiry, and keeps the refresh token only in the session's memory. |
| Password logins | What a password means for a role that logs in with tokens, one kind per installation: an access token (`postgresql`, the default) or a client secret that the gateway exchanges for the client's token (`client-secret`). |
| Client-secret login | A login whose password is the client's secret: the gateway gets the client's token from the identity provider, with the user as the client ID, and renews it while the session lasts. |
| Token session | A client session that logged in with a token: it ends when its token expires, unless the gateway renews the token of a client-secret login. |
| Subject mapping | The DBA's mapping of an OpenID subject to one database role. |
| Readiness check | The check of an instance, before it serves clients, that every role and grant it needs exists. |
| Client admission | Whether the identity provider admits a client's account to the database through the gateway: with `role`, only an enabled account that holds `sgc-gateway-client`; with `none`, every login the database accepts. It can only refuse. |
| Password session | A client session that logged in with a database password; each instance checks the accounts of its own open password sessions every admission interval. |
| Repeated refusal | A client refused 20 times within a minute, reported once per minute. |
| Fresh grant read | A read of a schema's grants from the catalog that decides again a write its grant snapshot refuses, at most once per schema and instance per minimum interval. |
