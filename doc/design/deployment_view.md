# Deployment View

OS-1 runs locally on Docker Compose (`ddc-demo`) with these services:

* Keycloak, with the realm `config/keycloak/realm-ddc.json` that the tests use;
* Vault, from which the gateway reads its secrets (ADR-137);
* Traefik, in front of the gateway: it terminates TLS for HTTP and forwards HTTP/2 as `h2c`, and it passes the database
  wire protocol's TLS through on its own TCP entry point to a protocol connector of the gateway (ADR-133);
* one gateway instance on embedded Jetty (ADR-132);
* `pg-config`, the configuration database;
* `pg-reference` and `pg-replica`, both PostgreSQL 18.

OS-2 adds a second gateway instance behind the same Traefik. The configuration database must be highly available
in production (ADR-62).
