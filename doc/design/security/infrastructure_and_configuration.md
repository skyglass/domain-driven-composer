<!-- Kept current by the maintain-security-considerations skill; issue write-the-threat-model completes it. -->
# Infrastructure and Configuration

Yes.

The gateway connects to PostgreSQL, Keycloak, Vault, and object storage, behind Traefik.

## Threats

### The Gateway Trusts an Unknown Database
`thrt~the-gateway-trusts-an-unknown-database~1`

A gateway that accepted any certificate from PostgreSQL would forward clients' logins and statements to whoever answers at the database's address.

Status: proposed

Needs: dsn

## Required Controls

* verify PostgreSQL with `verify-full` against its CA and host name
* keep every key and trust anchor in Vault, rotated without a restart
* accept TLS only in every environment, the tests included

## Mitigations

* `dsn~database-certificate-at-the-gateway~1` (ADR-161) mitigates `thrt~the-gateway-trusts-an-unknown-database~1`;
  `dsn~shared-test-database-container~1` (ADR-35) keeps the test environment TLS-only.

## Applicable Questions

* Which connections does the change open, and how is each peer verified?
* Which settings could weaken it, and what are their defaults?
