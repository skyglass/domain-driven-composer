# Threat Model

What each compromise or mistake can reach, one row per threat of the security assessment
([Security Considerations](../security_considerations.md)); `write-the-threat-model` adds STRIDE per trust boundary.

| Row | Compromise or mistake | What it can reach | Threat |
|---|---|---|---|
| T1 | A gateway instance is compromised | Only what each connected client's own login may do, while it is connected | `thrt~gateway-acts-with-rights-of-its-own~1` |
| T2 | A token issued to another client is replayed | A database session as that subject, without the database-only scope refused | `thrt~a-token-issued-for-another-purpose-logs-in~1` |
| T3 | A log, exception, or metric is read | Credentials, tokens, row values, or personal data printed into it | `thrt~secrets-or-personal-data-reach-a-log~1` |
| T4 | The repository is read | Every secret ever committed, in its history | `thrt~a-secret-is-committed-to-the-repository~1` |
| T5 | A man in the middle between client and gateway | Password logins relayed when channel binding is off | `thrt~channel-binding-is-downgraded~1` |
| T6 | A host answers at the database's address | Clients' logins and statements forwarded to it | `thrt~the-gateway-trusts-an-unknown-database~1` |
