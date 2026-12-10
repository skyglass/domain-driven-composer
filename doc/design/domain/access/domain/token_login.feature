@domain
Feature: Token Login
  Decides when the gateway renews the token of a client-secret login.

  @id:scn~domain-token-login_renews-thirty-seconds-before-the-expiry~1
  # Covers: dom~token-login~1
  # Needs: at
  Scenario: A Token Is Renewed 30 Seconds Before Its Expiry
    Given a client-secret login of role "payments_feed" whose token expires at 12:05:00
    When it is 12:00:00
    Then the gateway renews the token at 12:04:30

  @id:scn~domain-token-login_renews-a-short-token-halfway-to-its-expiry~1
  # Covers: dom~token-login~1
  # Needs: at
  Scenario: A Token That Expires Within a Minute Is Renewed Halfway to Its Expiry
    Given a client-secret login of role "payments_feed" whose token expires at 12:00:10
    When it is 12:00:00
    Then the gateway renews the token at 12:00:05

  @id:scn~domain-token-login_renews-an-expired-token-now~1
  # Covers: dom~token-login~1
  # Needs: at
  Scenario: A Token Past Its Expiry Is Renewed Now
    Given a client-secret login of role "payments_feed" whose token expires at 12:00:00
    When it is 12:00:03
    Then the gateway renews the token at 12:00:03
