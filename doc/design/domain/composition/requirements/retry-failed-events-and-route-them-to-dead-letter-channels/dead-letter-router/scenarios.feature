@pending
Feature: dead-letter-router
  Every consumer group must retry an event its handler fails on by a configured policy (attempts, backoff, errors that are not retried), then route it to the group's dead-letter channel, holding back the later events of the same stream for that group while other streams continue; a person or a rule must be able to decide on a dead letter (retry, skip with a reason, or route it to another handler) as often as needed, each decision recorded and applied once.

  @id:scn~composition.dead-letter-router-retries-a-failed-event-by-its-policy~1
  # Covers: req~retry-failed-events-and-route-them-to-dead-letter-channels~1
  # Covers: uc~composition.dead-letter-router~1
  Scenario: Retry a failed event by its policy
    Given consumer group "statements" retries 5 times with a backoff from 1 second to 1 minute
    When its handler fails twice on "MoneyDeposited" of "acc-42" and then succeeds
    Then the event is handled after the third attempt, and no dead letter is created

  @id:scn~composition.dead-letter-router-routes-an-exhausted-event-to-the-dead-letter-channel~1
  # Covers: req~retry-failed-events-and-route-them-to-dead-letter-channels~1
  # Covers: uc~composition.dead-letter-router~1
  Scenario: Route an exhausted event to the dead-letter channel
    Given consumer group "notifications" retries 3 times and routes to dead-letter channel "notifications.dead"
    When its handler fails 3 times on an event of "acc-42"
    Then the event is in "notifications.dead" with every attempt and its error code

  @id:scn~composition.dead-letter-router-holds-back-the-later-events-of-the-same-stream~1
  # Covers: req~retry-failed-events-and-route-them-to-dead-letter-channels~1
  # Covers: uc~composition.dead-letter-router~1
  Scenario: Hold back the later events of the same stream
    Given an event of "acc-42" is in "notifications.dead"
    When later events of "acc-42" and of "acc-7" arrive
    Then the events of "acc-7" are handled, and those of "acc-42" wait behind the dead letter in order

  @id:scn~composition.dead-letter-router-retries-a-dead-letter-more-than-once~1
  # Covers: req~retry-failed-events-and-route-them-to-dead-letter-channels~1
  # Covers: uc~composition.dead-letter-router~1
  Scenario: Retry a dead letter more than once
    Given a dead letter of "acc-42" was retried and failed again
    When the administrator retries it a second time after a fix
    Then it is handled, the waiting events of "acc-42" follow in order, and its history shows both decisions and every attempt

  @id:scn~composition.dead-letter-router-skips-a-dead-letter-with-a-reason~1
  # Covers: req~retry-failed-events-and-route-them-to-dead-letter-channels~1
  # Covers: uc~composition.dead-letter-router~1
  Scenario: Skip a dead letter with a reason
    When the administrator skips a dead letter of "acc-42" with the reason "customer unsubscribed"
    Then the skip is recorded with the reason and the administrator, and the waiting events of "acc-42" are handled

  @id:scn~composition.dead-letter-router-applies-a-repeated-decision-once~1
  # Covers: req~retry-failed-events-and-route-them-to-dead-letter-channels~1
  # Covers: uc~composition.dead-letter-router~1
  Scenario: Apply a repeated decision once
    When the same retry decision with the same decision ID arrives twice
    Then the dead letter is retried once, and the second request is answered with the first one's outcome
