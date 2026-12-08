# Log In with an OpenID Token

`req~log-in-with-an-openid-token~1`

A client must be able to log in through the database protocol with an OpenID access token of the configured identity provider; the gateway validates the token and forwards the login of the role the DBA mapped to its subject; an invalid or expired token is refused before anything reaches the database.

Status: proposed

Covers:
- `feat~access~1`

Needs: scn, thrt
