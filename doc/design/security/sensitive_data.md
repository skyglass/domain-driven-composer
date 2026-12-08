<!-- Kept current by the maintain-security-considerations skill; issue write-the-threat-model completes it. -->
# Sensitive Data Handling

Yes.

The gateway relays client statements and their rows, logins, tokens, and secrets read from Vault (ADR-137).

## Threats

### Secrets or Personal Data Reach a Log
`thrt~secrets-or-personal-data-reach-a-log~1`

A credential, a token, a row value, or personal data written to a log, an exception message, or a metric would leave the database's protection.

Status: proposed

Needs: dsn

### A Secret Is Committed to the Repository
`thrt~a-secret-is-committed-to-the-repository~1`

A password, token, or key committed to the repository is published with it and stays in its history.

Status: proposed

Needs: dsn

## Required Controls

* redact credentials, tokens, row values, and personal data everywhere they could be printed
* read every secret through a secret reference, never from the repository or a command line
* scan every commit for secrets

## Mitigations

* `dsn~no-sensitive-data-in-logs~1` (ADR-136) mitigates `thrt~secrets-or-personal-data-reach-a-log~1`.

### Every Commit Is Scanned for Secrets
`dsn~secret-scan-of-every-commit~1`

The pre-commit hook scans the staged changes with gitleaks, and `scripts/local-ci.sh` scans the branch's own commits
before a merge; a finding stops the commit or the merge (maintainer, 2026-12-08).

Status: proposed

Covers:
- `thrt~a-secret-is-committed-to-the-repository~1`
- `constr~no-secrets-in-the-repository~1`

## Applicable Questions

* Which secrets and personal data does the change handle, and where could they be printed?
* Where does each secret come from, and how is it rotated?
