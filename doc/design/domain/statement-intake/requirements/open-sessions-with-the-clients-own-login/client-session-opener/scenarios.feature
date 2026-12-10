Feature: client-session-opener
  The gateway must open each session with the login the client gives, forwarded to the reference database, and must hold no database credentials of its own for client sessions; a login the database refuses must be refused to the client the same way.

  Background:
    Given the DBA created role "teller" with a password

  @id:scn~statement-intake.client-session-opener-forwards-a-password-login~1
  # Covers: req~open-sessions-with-the-clients-own-login~1
  # Covers: uc~statement-intake.client-session-opener~1
  # Needs: at
  Scenario Outline: Forward a password login, with channel binding as the client asks
    When the teller logs in through the gateway with that password and channel binding "<channel_binding>"
    Then the session runs as "teller" on the reference database

    Examples:
      | channel_binding |
      | prefer          |
      | require         |

  @id:scn~statement-intake.client-session-opener-refuses-a-wrong-password-as-the-database-does~1
  # Covers: req~open-sessions-with-the-clients-own-login~1
  # Covers: uc~statement-intake.client-session-opener~1
  # Needs: at
  Scenario: Refuse a wrong password as the database does
    When the teller logs in through the gateway with a wrong password
    Then the login is refused with the database's answer to a wrong password, SQLSTATE "28P01"

  @id:scn~statement-intake.client-session-opener-refuses-a-reference-whose-certificate-cannot-be-verified~1
  # Covers: req~open-sessions-with-the-clients-own-login~1
  # Covers: uc~statement-intake.client-session-opener~1
  # Needs: at
  Scenario: Refuse a session when the reference database's certificate cannot be verified
    Given reference "unverified" names a host that the database's certificate does not name
    When the teller logs in through the gateway to database "unverified"
    Then the login is refused with an error code naming reference "unverified" and the mitigation to check its certificate

  @id:scn~statement-intake.client-session-opener-refuses-channel-binding-to-the-gateways-own-certificate~1
  # Covers: req~open-sessions-with-the-clients-own-login~1
  # Covers: uc~statement-intake.client-session-opener~1
  # Needs: at
  Scenario Outline: Refuse channel binding when the gateway presents its own certificate
    Given the gateway presents its own certificate instead of the database's
    When the teller logs in through the gateway with that password and channel binding "<channel_binding>"
    Then <outcome>

    Examples:
      | channel_binding | outcome                                                                                                 |
      | disable         | the session runs as "teller" on the reference database                                                  |
      | prefer          | the login is refused with an error code whose mitigation names channel_binding=disable and token logins |
      | require         | the login is refused with an error code whose mitigation names channel_binding=disable and token logins |
