@pending
Feature: correct-a-wrong-deposit
  A wrongly recorded event must be corrected by a correction event and a replay of every later event of the account, never by changing history.

  @domain @integration @component
  @id:scn~rewind-bank.corrects-a-deposit-and-replays-the-transfer-and-the-interest~1
  # Covers: req~rewind-bank.correct-a-wrong-deposit~1
  Scenario: Corrects a Deposit and Replays the Transfer and the Interest
    Given "acc-42" received a deposit recorded as 100 instead of 1000, then sent 50 to "acc-7", then got 10% interest
    When the bank corrects the deposit to 1000
    Then "acc-42" has a balance of 1045 instead of 55
    And the stored events still hold the deposit of 100, followed by "EventCorrected"

  @integration
  @id:scn~rewind-bank.does-not-notify-the-customer-again-on-replay~1
  # Covers: req~rewind-bank.correct-a-wrong-deposit~1
  Scenario: Does Not Notify the Customer Again on Replay
    Given "customer-notifier" notified "anna" of each deposit, and its handler skips on replay
    When the bank corrects the deposit and every later event is replayed
    Then "anna" gets no repeated notification, and her statement shows the corrected amounts

  @integration
  @id:scn~rewind-bank.shows-what-was-believed-before-the-correction~1
  # Covers: req~rewind-bank.correct-a-wrong-deposit~1
  Scenario: Shows What Was Believed Before the Correction
    Given the correction above was recorded at 12:00
    When the analyst reads the balance of "acc-42" as recorded at 11:59
    Then it is 55, and as recorded now it is 1045
