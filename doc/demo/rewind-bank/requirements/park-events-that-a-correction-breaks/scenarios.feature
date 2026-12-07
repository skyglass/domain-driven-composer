@pending
Feature: park-events-that-a-correction-breaks
  When a correction makes a later event break a rule, that event and every later event of the same stream must be parked as dead letters for a person to decide, keeping their history; a decision replays them through the same handlers.

  @domain @integration
  @id:scn~rewind-bank.parks-a-withdrawal-that-a-correction-overdraws~1
  # Covers: req~rewind-bank.park-events-that-a-correction-breaks~1
  Scenario: Parks a Withdrawal that a Correction Overdraws
    Given "acc-42" received a deposit recorded as 1000 instead of 100, then a withdrawal of 500, then interest
    When the bank corrects the deposit to 100
    Then the withdrawal and the interest are parked as dead letters with error code "E-DEMO-1"
    And "acc-42" shows a balance of 100 marked "needs a decision"

  @integration
  @id:scn~rewind-bank.resolves-a-dead-letter-by-allowing-an-overdraft~1
  # Covers: req~rewind-bank.park-events-that-a-correction-breaks~1
  Scenario: Resolves a Dead Letter by Allowing an Overdraft
    Given the parked withdrawal above
    When the administrator retries it with an approved overdraft
    Then the withdrawal and the interest are replayed, and "acc-42" shows -400 and the overdraft approval

  @integration
  @id:scn~rewind-bank.resolves-a-dead-letter-by-reversing-the-withdrawal~1
  # Covers: req~rewind-bank.park-events-that-a-correction-breaks~1
  Scenario: Resolves a Dead Letter by Reversing the Withdrawal
    Given the parked withdrawal above
    When the administrator discards it with a reversal
    Then "DeadLetterDiscarded" and "WithdrawalReversed" are stored, the interest is replayed, and "acc-42" shows 110

  @integration
  @id:scn~rewind-bank.parks-both-sides-of-a-transfer~1
  # Covers: req~rewind-bank.park-events-that-a-correction-breaks~1
  Scenario: Parks Both Sides of a Transfer
    Given a correction overdraws the debit of transfer "t-3" from "acc-42" to "acc-7"
    Then transfer "t-3" and its credit on "acc-7" are parked too, and "acc-7" is marked "needs a decision"

  @integration
  @id:scn~rewind-bank.travels-back-to-see-a-dead-letter-as-it-was-parked~1
  # Covers: req~rewind-bank.park-events-that-a-correction-breaks~1
  Scenario: Travels Back to See a Dead Letter as it Was Parked
    Given the withdrawal was parked at 12:00 and retried at 14:00
    When the analyst reads the dead letter as of 13:00
    Then its status is "parked" with the reason and the events that were waiting

  @component
  @id:scn~rewind-bank.parks-a-refused-feed-message~1
  # Covers: req~rewind-bank.park-events-that-a-correction-breaks~1
  Scenario: Parks a Refused Feed Message
    Given "payments-feed" sends a deposit to unknown account "acc-404"
    Then it is parked as a dead letter with the refusal's error code
    And after "acc-404" is opened, a retry stores the deposit

  @component
  @id:scn~rewind-bank.parks-a-delivery-the-statement-worker-cannot-take~1
  # Covers: req~rewind-bank.park-events-that-a-correction-breaks~1
  Scenario: Parks a Delivery the Statement Worker Cannot Take
    Given "statement-worker" fails three times on event "MoneyDeposited" of channel "ledger"
    Then the delivery is parked as a dead letter
    And a retry delivers it again in order
