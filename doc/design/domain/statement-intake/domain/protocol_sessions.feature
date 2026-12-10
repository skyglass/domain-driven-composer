@domain
Feature: Protocol Sessions
  Admits protocol sessions up to the instance's session limit and drains them before the instance shuts down.

  Background:
    Given the session limit is 2
    And the drain timeout is 20 seconds

  @id:scn~domain-protocol-sessions_admits-a-session-below-the-limit~1
  # Covers: dom~protocol-sessions~1
  # Needs: at
  Scenario: A Session Below the Limit Is Admitted
    Given 1 session is open
    When a session is admitted
    Then it is admitted, and 2 sessions are open

  @id:scn~domain-protocol-sessions_refuses-a-session-at-the-limit~1
  # Covers: dom~protocol-sessions~1
  # Needs: at
  Scenario: A Session at the Limit Is Refused
    Given 2 sessions are open
    When a session is admitted
    Then it is refused with SQLSTATE "53300", and 2 sessions are open

  @id:scn~domain-protocol-sessions_admits-again-when-a-session-ends~1
  # Covers: dom~protocol-sessions~1
  # Needs: at
  Scenario: A Session Is Admitted Again When One Ends
    Given 2 sessions are open
    When one session ends and a session is admitted
    Then it is admitted, and 2 sessions are open

  @id:scn~domain-protocol-sessions_refuses-every-session-while-draining~1
  # Covers: dom~protocol-sessions~1
  # Needs: at
  Scenario: Every Session Is Refused While the Instance Drains
    Given no session is open
    And the instance drains
    When a session is admitted
    Then it is refused with SQLSTATE "57P01"

  @id:scn~domain-protocol-sessions_ends-idle-sessions-at-once~1
  # Covers: dom~protocol-sessions~1
  # Needs: at
  Scenario: An Idle Session Ends at Once When the Instance Drains
    Given 1 idle session is open
    When the instance drains
    Then the session ends at once

  @id:scn~domain-protocol-sessions_ends-a-transaction-session-when-its-transaction-ends~1
  # Covers: dom~protocol-sessions~1
  # Needs: at
  Scenario: A Session in a Transaction Ends When Its Transaction Ends
    Given 1 session in a transaction is open
    And the instance drains
    When its transaction ends 10 seconds later
    Then the session ends at once

  @id:scn~domain-protocol-sessions_ends-a-transaction-session-at-the-drain-timeout~1
  # Covers: dom~protocol-sessions~1
  # Needs: at
  Scenario: A Session in a Transaction Ends at the Drain Timeout
    Given 1 session in a transaction is open
    When the instance drains
    Then the session ends 20 seconds later, even in its transaction
