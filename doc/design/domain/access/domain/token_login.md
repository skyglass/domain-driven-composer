# Token Login

`dom~token-login~1`

A Token Login is a validated token login of one role, with the token's subject and expiry. PostgreSQL checks a token
only at login, so the gateway decides how long the session lives: a session of a forwarded access token ends at the
token's expiry; a client-secret or refresh-token login is renewable, and the gateway gets a new token before the
expiry, 30 seconds before it, or halfway there for a token that expires sooner, never earlier than now. Its rules are the
scenarios of [token_login.feature](token_login.feature), run by `TokenLoginDomainAcceptanceTest`.

Needs: scn
