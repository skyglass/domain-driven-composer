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
* Open: a database provider's jar runs inside the gateway with its privileges and sees its clients' logins; install
  only providers you trust, scanned like every dependency. A provider that throws ends only its own session
  (`GuardedProviderSession`, ADR-151), and an instance refuses to start with a jar that fails to load (`E-SGC-47`), but
  nothing sandboxes a provider (`write-the-threat-model`).
* The PostgreSQL provider's login shim (DB-8) hands the client's token only to PostgreSQL, over TLS that verifies the
  database (ADR-161); the driver reaches the shim through an in-memory socket, never the network.
