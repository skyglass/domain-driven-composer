@integration
Feature: deadline-keeper
  The apply keeps an asynchronous write whose deadline passed before its apply as a dead letter, and applies a write
  whose deadline has not passed.

  Background:
    Given the DBA created role "teller" with a password and its grants on schemas "accounts" and "transfers"
    And the gateway's apply login may write the schema "transfers" of reference "rewind-bank"
    And the DBA gave the gateway the catalog login of reference "rewind-bank"

  @id:scn~log-apply.deadline-keeper-keeps-a-write-past-its-deadline-as-a-dead-letter~1
  # Covers: req~drop-asynchronous-writes-past-their-deadline~1
  # Covers: uc~log-apply.deadline-keeper~1
  # Needs: at
  Scenario: Keep a write whose deadline passed before its apply as a dead letter
    Given the gateway's apply of buffered schemas is held
    And the teller wrote "/* sgc: async key='pay-4811' deadline='1 s' */ INSERT INTO transfers.transfer (id, amount) VALUES (4811, 10)" through the gateway
    And 2 seconds passed
    When the gateway applies the log
    Then the key "pay-4811" has one dead letter
    And "SHOW GATEWAY OUTCOME 'pay-4811'" shows the state "dead letter" with the SQLSTATE "57014" and the error code "W-SGC-139"
    And the row 4811 of "transfers.transfer" does not exist once the gateway applied the log

  @id:scn~log-apply.deadline-keeper-applies-a-write-before-its-deadline~1
  # Covers: req~drop-asynchronous-writes-past-their-deadline~1
  # Covers: uc~log-apply.deadline-keeper~1
  # Needs: at
  Scenario: Apply a write whose deadline has not passed
    Given the teller wrote "/* sgc: async key='pay-4812' deadline='1 min' */ INSERT INTO transfers.transfer (id, amount) VALUES (4812, 10)" through the gateway
    When the gateway applies the log
    Then the row 4812 of "transfers.transfer" exists once the gateway applied the log
