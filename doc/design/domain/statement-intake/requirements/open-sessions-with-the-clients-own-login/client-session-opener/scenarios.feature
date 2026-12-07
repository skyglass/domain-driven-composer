@pending
Feature: client-session-opener
  The gateway must open each session with the login the client gives, forwarded to the reference database, and must hold no database credentials of its own for client sessions; a login the database refuses must be refused to the client the same way.

  @id:scn~statement-intake.client-session-opener-forwards-a-password-login~1
  # Covers: req~open-sessions-with-the-clients-own-login~1
  # Covers: uc~statement-intake.client-session-opener~1
  Scenario: Forward a password login
    Given the DBA created role "bank_app" with a password
    When the client logs in through the gateway as "bank_app" with that password
    Then the session runs as "bank_app" on the reference database

  @id:scn~statement-intake.client-session-opener-refuses-a-wrong-password-as-the-database-does~1
  # Covers: req~open-sessions-with-the-clients-own-login~1
  # Covers: uc~statement-intake.client-session-opener~1
  Scenario: Refuse a wrong password as the database does
    When the client logs in through the gateway as "bank_app" with a wrong password
    Then the login is refused with the database's answer to a wrong password
