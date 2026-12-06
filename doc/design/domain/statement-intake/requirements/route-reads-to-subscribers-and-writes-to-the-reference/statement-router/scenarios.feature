@pending
Feature: statement-router
  The gateway must send every write and every statement of an explicit transaction to the reference, and may send a read-only statement outside a transaction to a subscriber that has applied at least the last write of the session, so that reads scale out while every client still reads its own writes; when no subscriber is caught up, or a statement cannot be proven read-only, it goes to the reference.

  @id:scn~statement-intake.statement-router-sends-a-read-to-a-caught-up-subscriber~1
  # Covers: req~route-reads-to-subscribers-and-writes-to-the-reference~1
  # Covers: uc~statement-intake.statement-router~1
  Scenario: Send a read to a caught-up subscriber
    Given subscriber "replica-1" has applied every transaction
    When the analyst runs a "SELECT" outside a transaction through the gateway
    Then it runs on "replica-1"

  @id:scn~statement-intake.statement-router-reads-its-own-write~1
  # Covers: req~route-reads-to-subscribers-and-writes-to-the-reference~1
  # Covers: uc~statement-intake.statement-router~1
  Scenario: Read its own write
    Given the client application has just saved account "acc-42" and "replica-1" has not applied it yet
    When the same session reads account "acc-42"
    Then the read runs on the reference and returns the new balance

  @id:scn~statement-intake.statement-router-sends-writes-and-transactions-to-the-reference~1
  # Covers: req~route-reads-to-subscribers-and-writes-to-the-reference~1
  # Covers: uc~statement-intake.statement-router~1
  Scenario: Send writes and transactions to the reference
    When a session runs a "SELECT" inside an explicit transaction, or a statement that is not proven read-only
    Then it runs on the reference
