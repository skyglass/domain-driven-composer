Feature: protocol-session-keeper
  The gateway must take at most a configured number of protocol sessions per instance and refuse one more with the database's answer to too many connections and a mitigation; when an instance drains, it must accept no new session, end its idle sessions at once so that their clients reconnect to another instance, and let a session in a transaction finish within the drain timeout.

  Background:
    Given the DBA created role "teller" with a password

  @id:scn~statement-intake.protocol-session-keeper-refuses-a-session-above-the-limit~1
  # Covers: req~bound-and-drain-protocol-sessions~1
  # Covers: uc~statement-intake.protocol-session-keeper~1
  # Needs: at
  Scenario: Refuse a session above the instance's limit
    Given the instance takes at most 2 protocol sessions
    And two tellers are logged in through the gateway
    When a third teller logs in through the gateway
    Then the login is refused with SQLSTATE "53300" and an error code whose mitigation names more instances and the session limit
    And the instance still reports itself ready

  @id:scn~statement-intake.protocol-session-keeper-ends-idle-sessions-when-the-instance-drains~1
  # Covers: req~bound-and-drain-protocol-sessions~1
  # Covers: uc~statement-intake.protocol-session-keeper~1
  # Needs: at
  Scenario: End idle sessions at once when the instance drains
    Given a teller is logged in through the gateway and runs no statement
    When the instance starts to drain
    Then the teller's session ends with SQLSTATE "57P01" and an error code whose mitigation says to reconnect
    And the instance accepts no new session

  @id:scn~statement-intake.protocol-session-keeper-lets-a-transaction-finish-within-the-drain-timeout~1
  # Covers: req~bound-and-drain-protocol-sessions~1
  # Covers: uc~statement-intake.protocol-session-keeper~1
  # Needs: at
  Scenario: Let a transaction finish within the drain timeout
    Given the instance's drain timeout is 3 seconds
    And a teller is logged in through the gateway and has begun a transaction
    When the instance starts to drain
    And the teller commits the transaction 1 second later
    Then the commit succeeds
    And the teller's session then ends with SQLSTATE "57P01"

  @id:scn~statement-intake.protocol-session-keeper-ends-a-transaction-that-outlasts-the-drain-timeout~1
  # Covers: req~bound-and-drain-protocol-sessions~1
  # Covers: uc~statement-intake.protocol-session-keeper~1
  # Needs: at
  Scenario: End a transaction that outlasts the drain timeout
    Given the instance's drain timeout is 3 seconds
    And a teller is logged in through the gateway and has begun a transaction
    When the instance starts to drain
    And 3 seconds pass without a commit
    Then the teller's session ends with SQLSTATE "57P01"
    And the transaction is rolled back
