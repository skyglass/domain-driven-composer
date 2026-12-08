# Tier Segregation and Trusted-Operator Boundary

Yes. Clients, Traefik, the gateway's instances, PostgreSQL, Keycloak, Vault, and object storage sit on different trust levels, and operators administer the gateway.

## Main Threats

None recorded yet; see the open threats below.

## Required Controls

* each boundary authenticates its peer; the gateway holds no rights on client data (`constr~gateway-acts-for-no-one~1`)

## Mitigations

No threat recorded yet.

## Residual Risk and Open Threats

* Open: STRIDE per trust boundary (`write-the-threat-model`).
