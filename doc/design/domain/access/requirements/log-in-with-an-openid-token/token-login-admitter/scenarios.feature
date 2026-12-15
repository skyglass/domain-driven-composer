Feature: token-login-admitter
  A client must be able to log in through the database protocol with an OpenID access token of the configured identity provider; the gateway validates the token and forwards the login of the role the DBA mapped to its subject; an invalid or expired token is refused before anything reaches the database.

  Background:
    Given the DBA lets the roles "bank_app" and "payments_feed" log in with tokens of the realm "sgc" and the scope "sgc-database"
    And the DBA mapped the subject of client "bank-app" to role "bank_app" and of client "payments_feed" to role "payments_feed"

  @id:scn~access.token-login-admitter-admits-a-valid-token~1
  # Covers: req~log-in-with-an-openid-token~1
  # Covers: uc~access.token-login-admitter~1
  # Needs: at
  Scenario: Admit a valid token given as the password
    When client "bank-app" logs in through the gateway as "bank_app" with its access token as the password
    Then the session runs as "bank_app"

  @id:scn~access.token-login-admitter-refuses-an-expired-token~1
  # Covers: req~log-in-with-an-openid-token~1
  # Covers: uc~access.token-login-admitter~1
  # Needs: at
  Scenario: Refuse an expired token
    When client "bank-app" logs in through the gateway as "bank_app" with an expired access token as the password
    Then the login is refused with SQLSTATE "28000" and an error code whose mitigation names the scope, the expiry, and the subject's mapping
    And the token never reaches the database

  @id:scn~access.token-login-admitter-refuses-a-token-without-the-database-scope~1
  # Covers: req~log-in-with-an-openid-token~1
  # Covers: uc~access.token-login-admitter~1
  # Needs: at
  Scenario: Refuse a token without the database scope
    When client "bank-app" logs in through the gateway as "bank_app" with an access token without the scope "sgc-database"
    Then the login is refused with SQLSTATE "28000" and an error code whose mitigation names the scope, the expiry, and the subject's mapping

  @id:scn~access.token-login-admitter-refuses-an-unmapped-subject~1
  # Covers: req~log-in-with-an-openid-token~1
  # Covers: uc~access.token-login-admitter~1
  # Needs: at
  Scenario: Refuse a token whose subject is not mapped, and tell the operator which subject
    When a client logs in through the gateway as "bank_app" with a valid access token of a subject the DBA did not map
    Then the login is refused with SQLSTATE "28000" and an error code whose mitigation names the scope, the expiry, and the subject's mapping
    And the gateway's log names the subject for the DBA to map, and the client's answer does not

  @id:scn~access.token-login-admitter-relays-a-database-password-login~1
  # Covers: req~log-in-with-an-openid-token~1
  # Covers: uc~access.token-login-admitter~1
  # Needs: at
  Scenario: Relay a database password login unchanged
    Given the DBA lets the role "ben" log in with its database password
    When ben logs in through the gateway as "ben" with his database password
    Then the session runs as "ben"
    And the gateway never saw the password, because SCRAM ran between the client and the database

  @id:scn~access.token-login-admitter-exchanges-a-client-secret~1
  # Covers: req~log-in-with-an-openid-token~1
  # Covers: uc~access.token-login-admitter~1
  # Needs: at
  Scenario: Exchange a client secret for the client's token
    Given the installation sets "sgc.gateway.protocol.password-logins" to "client-secret"
    When client "payments_feed" logs in through the gateway as "payments_feed" with its client secret as the password
    Then the session runs as "payments_feed"
    And neither the secret nor the token reached the client's side of the connection again

  @id:scn~access.token-login-admitter-ends-a-session-when-its-token-expires~1
  # Covers: req~log-in-with-an-openid-token~1
  # Covers: uc~access.token-login-admitter~1
  # Needs: at
  Scenario: End a session when its token expires
    Given client "bank-app" logged in through the gateway as "bank_app" with an access token that expires in 5 seconds
    When the token expires
    Then the gateway ends the session with an error code whose mitigation tells a pool to keep its connections' lifetime below the token's

  @id:scn~access.token-login-admitter-renews-a-client-secret-sessions-token~1
  # Covers: req~log-in-with-an-openid-token~1
  # Covers: uc~access.token-login-admitter~1
  # Needs: at
  Scenario: Keep a client-secret session open past its first token
    Given the installation sets "sgc.gateway.protocol.password-logins" to "client-secret"
    And client "payments_feed" logged in through the gateway with its client secret, and its first token expires in 5 seconds
    When the first token expires
    Then the gateway has renewed the token with the client's secret, and the session still runs as "payments_feed"

  @id:scn~access.token-login-admitter-refuses-every-failed-client-secret-like-a-wrong-password~1
  # Covers: req~log-in-with-an-openid-token~1
  # Covers: uc~access.token-login-admitter~1
  # Needs: at
  Scenario Outline: Refuse a wrong secret, an unknown client, and a disabled client alike
    Given the installation sets "sgc.gateway.protocol.password-logins" to "client-secret"
    When <login>
    Then the login is refused with SQLSTATE "28P01" and "password authentication failed for user", which does not say why
    And the gateway's log names the client and why it was refused, but not the secret

    Examples:
      | case             | login                                                                                 |
      | wrong secret     | client "payments_feed" logs in through the gateway with a wrong secret                |
      | unknown client   | client "bank_app", which the realm does not know, logs in through the gateway         |
      | disabled client  | client "payments_feed", which the administrator disabled, logs in with its secret     |

  @id:scn~access.token-login-admitter-ends-the-session-of-a-client-disabled-at-its-renewal~1
  # Covers: req~log-in-with-an-openid-token~1
  # Covers: uc~access.token-login-admitter~1
  # Needs: at
  Scenario: End the session of a client the administrator disabled, at its next renewal
    Given the installation sets "sgc.gateway.protocol.password-logins" to "client-secret"
    And client "payments_feed" logged in through the gateway with its client secret, and its first token expires in 5 seconds
    When the administrator disables client "payments_feed" and the first token expires
    Then the gateway ends the session with an error code whose mitigation names the client's secret and its account

  @id:scn~access.token-login-admitter-exchanges-a-refresh-token~1
  # Covers: req~log-in-with-an-openid-token~1
  # Covers: uc~access.token-login-admitter~1
  # Needs: at
  Scenario: Exchange a person's refresh token for her own access token
    Given the DBA mapped the subject of person "aria" to role "aria"
    When "aria" logs in through the gateway as "aria" with her refresh token as the password
    Then the session runs as "aria"
    And the refresh token reached neither the database nor the gateway's log

  @id:scn~access.token-login-admitter-renews-with-the-newest-refresh-token~1
  # Covers: req~log-in-with-an-openid-token~1
  # Covers: uc~access.token-login-admitter~1
  # Needs: at
  Scenario: Renew with the newest refresh token when the provider rotates them
    Given the identity provider rotates refresh tokens, and its access tokens expire in 10 seconds
    And the DBA mapped the subject of person "aria" to role "aria"
    And "aria" logged in through the gateway as "aria" with her refresh token
    When her access token is renewed twice
    Then each renewal used the refresh token the one before returned, and the session still runs as "aria"

  @id:scn~access.token-login-admitter-refuses-every-failed-refresh-token-like-a-wrong-password~1
  # Covers: req~log-in-with-an-openid-token~1
  # Covers: uc~access.token-login-admitter~1
  # Needs: at
  Scenario Outline: Refuse a revoked refresh token, a disabled account, and an account without the role alike
    Given the DBA mapped the subject of person "aria" to role "aria"
    And <state>
    When "aria" logs in through the gateway as "aria" with her refresh token as the password
    Then the login is refused with SQLSTATE "28P01" and "password authentication failed for user", which does not say why
    And the gateway's log names the role and why it was refused, but not the refresh token

    Examples:
      | case                 | state                                                            |
      | revoked              | aria logged out of the identity provider                        |
      | disabled account     | the administrator disabled aria's account                        |
      | without the role     | aria's account lacks "sgc-gateway-client"                        |

  @id:scn~access.token-login-admitter-ends-a-refresh-token-session-the-provider-refuses~1
  # Covers: req~log-in-with-an-openid-token~1
  # Covers: uc~access.token-login-admitter~1
  # Needs: at
  Scenario: End a refresh-token session when the provider refuses its renewal
    Given the identity provider's access tokens expire in 10 seconds
    And the DBA mapped the subject of person "aria" to role "aria"
    And "aria" logged in through the gateway as "aria" with her refresh token
    When aria logs out of the identity provider and her access token is due for renewal
    Then the gateway ends the session with an error code whose mitigation asks for a new refresh token

  @id:scn~access.token-login-admitter-refuses-a-bound-refresh-token~1
  # Covers: req~log-in-with-an-openid-token~1
  # Covers: uc~access.token-login-admitter~1
  # Needs: at
  Scenario: Refuse a refresh token bound to the tool's own key
    Given the DBA mapped the subject of person "aria" to role "aria"
    When "aria" logs in through the gateway as "aria" with a refresh token bound with DPoP to her tool's key
    Then the login is refused with an error code whose mitigation asks for a refresh token of a client without DPoP
