Feature: client-authorizer
  A client reaches PostgreSQL through the gateway only while its account at the identity provider is enabled and holds
  sgc-gateway-client; once connected, only its own role's grants decide, and PostgreSQL answers what they forbid.

  Background:
    Given the identity provider admits clients that hold "sgc-gateway-client"

  @id:scn~access.client-authorizer-admits-a-token-of-a-client-holding-the-role~1
  # Covers: req~client-authorization~1
  # Covers: uc~access.client-authorizer~1
  # Needs: at
  Scenario: Admit the token of a client that holds the gateway's client role
    Given client "statement-worker" holds "sgc-gateway-client"
    When client "statement-worker" logs in with its access token
    Then the login is admitted

  @id:scn~access.client-authorizer-refuses-a-token-without-the-role~1
  # Covers: req~client-authorization~1
  # Covers: uc~access.client-authorizer~1
  # Needs: at
  Scenario: Refuse the token of a client without the gateway's client role, as a wrong password
    Given client "noel" does not hold "sgc-gateway-client"
    When client "noel" logs in with its access token
    Then the login is refused with the answer of a wrong password, which does not say why

  @id:scn~access.client-authorizer-admits-a-password-login-of-an-enabled-account~1
  # Covers: req~client-authorization~1
  # Covers: uc~access.client-authorizer~1
  # Needs: at
  Scenario: Admit a password login of an enabled account that holds the role
    Given person "ben" holds "sgc-gateway-client"
    When ben logs in with his database password
    Then the login is admitted

  @id:scn~access.client-authorizer-refuses-a-password-login-of-a-disabled-account~1
  # Covers: req~client-authorization~1
  # Covers: uc~access.client-authorizer~1
  # Needs: at
  Scenario: Refuse a password login of a disabled account before it reaches the database
    Given person "ben" holds "sgc-gateway-client"
    And the administrator disabled ben's account at the identity provider
    When ben logs in with his database password
    Then the login is refused with the answer of a wrong password, which does not say why
    And the login never reached the database

  @id:scn~access.client-authorizer-refuses-a-password-login-while-the-provider-is-down~1
  # Covers: req~client-authorization~1
  # Covers: uc~access.client-authorizer~1
  # Needs: at
  Scenario: Refuse a password login while the identity provider cannot be asked
    Given person "ben" holds "sgc-gateway-client"
    And the identity provider cannot be asked
    When ben logs in with his database password
    Then the login is refused with an error code whose mitigation says to log in again later

  @id:scn~access.client-authorizer-ends-a-disabled-accounts-password-session~1
  # Covers: req~client-authorization~1
  # Covers: uc~access.client-authorizer~1
  # Needs: at
  Scenario: End the open password session of an account that was disabled
    Given person "ben" holds "sgc-gateway-client"
    And ben is logged in with his database password
    When the administrator disabled ben's account at the identity provider
    And the instance checks the accounts of its open password sessions
    Then ben's session ends with an error code whose mitigation names sgc-gateway-client
    And checking again ends nothing more

  @id:scn~access.client-authorizer-keeps-sessions-while-the-provider-is-down~1
  # Covers: req~client-authorization~1
  # Covers: uc~access.client-authorizer~1
  # Needs: at
  Scenario: Keep the open password sessions while the identity provider cannot be asked
    Given person "ben" holds "sgc-gateway-client"
    And ben is logged in with his database password
    When the identity provider cannot be asked
    And the instance checks the accounts of its open password sessions
    Then ben's session stays open

  @id:scn~access.client-authorizer-ends-a-renewed-session-without-the-role~1
  # Covers: req~client-authorization~1
  # Covers: uc~access.client-authorizer~1
  # Needs: at
  Scenario: End a client-secret session whose renewed token lacks the role
    Given client "payments_feed" holds "sgc-gateway-client"
    And client "payments_feed" is logged in with its client secret
    When the administrator takes "sgc-gateway-client" from client "payments_feed"
    And the gateway renews the client's token
    Then the session ends with an error code whose mitigation names sgc-gateway-client

  @id:scn~access.client-authorizer-admits-everyone-without-admission~1
  # Covers: req~client-authorization~1
  # Covers: uc~access.client-authorizer~1
  # Needs: at
  Scenario: Admit every login the database accepts when the admission is none
    Given the installation turns the admission off with "sgc.gateway.protocol.admission" set to "none"
    And client "noel" does not hold "sgc-gateway-client"
    When client "noel" logs in with its access token
    Then the login is admitted
