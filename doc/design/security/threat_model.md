# Threat Model

What each compromise or mistake can reach, one row per threat of the security assessment
([Security Considerations](../security_considerations.md)); `write-the-threat-model` adds STRIDE per trust boundary.

| Row | Compromise or mistake | What it can reach | Threat |
|---|---|---|---|
| T1 | A gateway instance is compromised | No rights of its own on client data: no role of its own and no switch to a client's role; rows T10 and T11 add what it holds and relays | `thrt~gateway-acts-with-rights-of-its-own~1` |
| T2 | A token issued to another client is replayed | A database session as that subject, without the database-only scope refused | `thrt~a-token-issued-for-another-purpose-logs-in~1` |
| T3 | A log, exception, or metric is read | Credentials, tokens, row values, or personal data printed into it | `thrt~secrets-or-personal-data-reach-a-log~1` |
| T4 | The repository is read | Every secret ever committed, in its history | `thrt~a-secret-is-committed-to-the-repository~1` |
| T5 | A man in the middle between client and gateway | Password logins relayed when channel binding is off | `thrt~channel-binding-is-downgraded~1` |
| T6 | A host answers at the database's address | Clients' logins and statements forwarded to it | `thrt~the-gateway-trusts-an-unknown-database~1` |
| T7 | A transaction log or a subscriber's copy is changed | Altered data applied as if it were the original | `thrt~a-replicated-transaction-is-altered~1` |
| T8 | A client sends more than the database applies | The threads, connections, and memory every client shares | `thrt~a-client-exhausts-the-gateways-resources~1` |
| T9 | A client's token expires or Keycloak disables it during a session | The session's role keeps its rights until the session ends | `thrt~a-token-session-outlives-its-token~1` |
| T10 | A gateway instance is compromised and its secrets copied | The database's TLS key, client secrets in `client-secret` mode, tokens until they expire, and the gateway's own credentials, usable from anywhere | `thrt~a-compromised-gateway-takes-the-secrets-it-holds~1` |
| T11 | A gateway instance is compromised while clients are connected | Every statement and row it relays, statements of its own with each connected client's rights, and sessions kept open after their clients left | `thrt~a-compromised-gateway-misuses-live-sessions~1` |
| T12 | A web page that a user of the internal network visits | Logins tried and sessions flooded from the user's browser through the gateway's WebSocket protocol | `thrt~a-web-page-opens-the-gateways-websocket~1` |
| T13 | A client names a host outside the gateway's certificate | A refused handshake if the server checked the name; a server the client did not mean, if the client skipped its own check | `thrt~a-client-names-a-host-outside-the-gateways-certificate~1` |
| T14 | Another account or application gets access to the gateway's bucket | The objects the gateway keeps, and the transaction logs built on them, to read, change, or delete | `thrt~others-than-the-gateway-use-its-bucket~1` |
| T15 | A foreign process reaches the peers' port of the instance group | Every entry of the group to read, votes, and entries of its own that reorder or forge a log | `thrt~a-foreign-process-joins-the-instance-group~1` |
| T16 | A former leader of the instance group, only paused or disconnected, keeps running a leader-only job after a successor started | The configuration database, written twice or out of order by two executions of the same job | `thrt~a-former-leader-acts-after-its-successor~1` |
| T17 | A caller tries logins to learn which accounts exist | Which accounts may log in, from refusal answers that say why | `thrt~a-login-refusal-reveals-accounts~1` |
