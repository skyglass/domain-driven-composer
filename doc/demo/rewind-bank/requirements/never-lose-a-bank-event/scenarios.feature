@pending
Feature: never-lose-a-bank-event
  No event of the bank may stay unprocessed by any consumer group: failures are retried by policy, then routed to a dead-letter channel where a person decides, as often as needed, and every effect happens once.

  @integration
  @id:scn~rewind-bank.retries-a-statement-until-it-succeeds~1
  # Covers: req~rewind-bank.never-lose-a-bank-event~1
  Scenario: Retries a Statement Until it Succeeds
    Given group "statements" retries 5 times from 1 second to 1 minute
    When "statement-worker" fails twice on a deposit of "acc-42"
    Then the statement is written on the third attempt

  @integration
  @id:scn~rewind-bank.routes-a-failing-notification-to-its-dead-letter-channel~1
  # Covers: req~rewind-bank.never-lose-a-bank-event~1
  Scenario: Routes a Failing Notification to its Dead Letter Channel
    Given group "notifications" retries 3 times and routes to "notifications.dead"
    When "customer-notifier" fails 3 times for "anna"
    Then the event is in "notifications.dead", "anna"'s later notifications wait in order, and "bob" is still notified

  @integration
  @id:scn~rewind-bank.retries-a-dead-letter-twice-and-then-succeeds~1
  # Covers: req~rewind-bank.never-lose-a-bank-event~1
  Scenario: Retries a Dead Letter Twice and Then Succeeds
    Given the dead letter of "anna" was retried once and failed again
    When the administrator retries it after fixing the mail settings
    Then "anna" gets each waiting notification once, in order, and the dead letter shows two decisions and every attempt

  @integration
  @id:scn~rewind-bank.skips-a-notification-with-a-reason~1
  # Covers: req~rewind-bank.never-lose-a-bank-event~1
  Scenario: Skips a Notification with a Reason
    When the administrator skips the dead letter of "anna" with the reason "address unknown"
    Then the skip and its reason are recorded, and her later notifications are sent

  @component
  @id:scn~rewind-bank.writes-a-statement-once-when-a-node-dies-mid-handler~1
  # Covers: req~rewind-bank.never-lose-a-bank-event~1
  Scenario: Writes a Statement Once When a Node Dies Mid Handler
    Given the node handling a deposit of "acc-42" dies after writing the statement and before confirming
    Then another node receives the deposit again and finds its processed mark, and the statement is written once

  @component
  @id:scn~rewind-bank.stores-a-resent-feed-deposit-once~1
  # Covers: req~rewind-bank.never-lose-a-bank-event~1
  Scenario: Stores a Resent Feed Deposit Once
    Given "payments-feed" timed out waiting for the answer to a deposit with idempotency key "pf-77"
    When it resends the deposit with "pf-77"
    Then one deposit is stored, and the resend gets the first answer

  @component
  @id:scn~rewind-bank.accounts-for-every-event-after-chaos~1
  # Covers: req~rewind-bank.never-lose-a-bank-event~1
  Scenario: Accounts for Every Event After Chaos
    Given 10,000 transfers, handlers failing at random, and one of 3 nodes killed
    When the reconciliation of every group runs
    Then every event is handled, skipped with a reason, or in a dead-letter channel, and health shows zero unaccounted events
