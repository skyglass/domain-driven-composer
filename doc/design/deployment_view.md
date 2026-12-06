# Deployment View

OS-1 runs locally on Docker Compose (`ddc-demo`) with these services:

* Keycloak;
* one gateway instance;
* `pg-config`, the configuration database;
* `pg-reference` and `pg-replica`, both PostgreSQL 18.

OS-2 adds a second gateway instance behind a TCP load balancer. The configuration database must be highly available
in production (ADR-62).
