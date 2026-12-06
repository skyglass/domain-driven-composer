@pending
Feature: token-login-admitter
  A client must be able to log in through the database protocol with an OpenID access token of the configured identity provider; the gateway validates the token and forwards the login of the role the DBA mapped to its subject; an invalid or expired token is refused before anything reaches the database.

  @id:scn~access.token-login-admitter-admits-a-valid-token~1
  # Covers: req~log-in-with-an-openid-token~1
  # Covers: uc~access.token-login-admitter~1
  Scenario: Admit a valid token
    Given the DBA mapped the subject of client "bank-app" to role "bank_app"
    When the client logs in through the gateway with a valid access token of the identity provider
    Then the session runs as "bank_app"

  @id:scn~access.token-login-admitter-refuses-an-expired-token~1
  # Covers: req~log-in-with-an-openid-token~1
  # Covers: uc~access.token-login-admitter~1
  Scenario: Refuse an expired token
    When the client logs in through the gateway with an expired access token
    Then the login is refused as the database refuses a wrong password, and nothing reaches the database
