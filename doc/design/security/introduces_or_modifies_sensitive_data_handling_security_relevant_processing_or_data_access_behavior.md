# Introduces or Modifies Sensitive Data Handling, Security-Relevant Processing, or Data Access Behavior

Yes. The gateway relays client statements and their rows, logins, and tokens, and reads secrets from Vault (ADR-137).

## Main Threats

### Secrets or Personal Data Reach a Log
`thrt~secrets-or-personal-data-reach-a-log~1`

A credential, a token, a row value, or personal data written to a log, an exception message, or a metric would leave the database's protection; this includes a password inside a statement the gateway relays, such as `ALTER ROLE ... PASSWORD`, which the protocol relay never logs (`statement-forwarder`'s canary scenario). A person's refresh token is a long-lived credential: the gateway holds it as `RefreshToken`, which prints as `***`, and keeps it only in the session's memory (`token-login-admitter`'s refresh-token scenario checks the log, the database, and the answer). Threat model: row T3.

Status: proposed

Covers:
- `req~open-sessions-with-the-clients-own-login~1`
- `constr~personal-data-can-be-forgotten~1`

Needs: dsn

### A Secret Is Committed to the Repository
`thrt~a-secret-is-committed-to-the-repository~1`

A password, token, or key committed to the repository is published with it and stays in its history. Threat model: row T4.

Status: proposed

Covers:
- `constr~no-secrets-in-the-repository~1`

Needs: dsn

## Required Controls

* redact credentials, tokens, row values, and personal data wherever they could be printed
* read every secret through a secret reference, never from the repository or a command line
* scan every commit for secrets

## Mitigations

| Threat | Decisions |
|---|---|
| `thrt~secrets-or-personal-data-reach-a-log~1` | ADR-136 `dsn~no-sensitive-data-in-logs~1` |
| `thrt~a-secret-is-committed-to-the-repository~1` | ADR-165 `dsn~secret-scan-of-every-commit~1` |

## Residual Risk and Open Threats

* A refresh-token session keeps the person's newest refresh token in the gateway's memory until the session ends, so a
  memory dump of an instance could reveal it; it is never written to a log, a metric, an answer, or storage.
* The analysis cache keeps recent statement texts, with the literals they carry, in each instance's memory (ADR-209); a
  memory dump could reveal them. They are never written to a log, a metric, or storage, and a refusal of a literal
  names its column and type, never the value (ADR-136).
