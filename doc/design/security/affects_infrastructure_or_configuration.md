# Affects Infrastructure or Configuration

Yes. The gateway connects to PostgreSQL, Keycloak, Vault, and object storage, behind Traefik, with keys and trust anchors from Vault.

## Main Threats

### The Gateway Trusts an Unknown Database
`thrt~the-gateway-trusts-an-unknown-database~1`

A gateway that accepted any certificate from PostgreSQL would forward clients' logins and statements to whoever answers at the database's address. Threat model: row T6.

Status: proposed

Covers:
- `req~open-sessions-with-the-clients-own-login~1`

Needs: dsn

## Required Controls

* verify PostgreSQL with `verify-full` against its CA and host name
* keep every key and trust anchor in Vault, rotated without a restart
* accept TLS only in every environment, the tests included

## Mitigations

| Threat | Decisions |
|---|---|
| `thrt~the-gateway-trusts-an-unknown-database~1` | ADR-161 `dsn~database-certificate-at-the-gateway~1`, ADR-35 `dsn~shared-test-database-container~1` |

## Residual Risk and Open Threats

* None recorded.
