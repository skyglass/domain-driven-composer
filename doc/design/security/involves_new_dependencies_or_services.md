# Involves New Dependencies or Services

Yes. The gateway depends on PostgreSQL with a validator module, Keycloak, Vault, Traefik, and object storage, and on the libraries of its build.

## Main Threats

None recorded yet; see the open threats below.

## Required Controls

* scan every dependency before a merge (Grype, failing on high severity, `.grype.yaml`)
* pin every container image

## Mitigations

No threat recorded yet.

## Residual Risk and Open Threats

* Open: a dependency with a known vulnerability, and a compromised container image (`write-the-threat-model`).
