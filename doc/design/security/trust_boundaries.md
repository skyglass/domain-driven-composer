<!-- Kept current by the maintain-security-considerations skill; issue write-the-threat-model completes it. -->
# Trust Boundaries

Assessment pending: `write-the-threat-model` writes this area's threats and mitigations.

The boundaries: client to Traefik, Traefik to the instances, the instances to PostgreSQL, Keycloak, Vault, and object
storage; STRIDE per boundary.

## Applicable Questions

* Which boundary does the change cross, and what does each side trust?
