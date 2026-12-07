@pending
Feature: replay-guard
  An event handler whose effect leaves the database, such as sending a notification, must be markable `@SkipOnReplay`, so that a reset, a rebuild, a correction, or a dead-letter retry recomputes every derived table but never repeats an outside effect; a handler that is not marked must be safe to repeat.

  @id:scn~composition.replay-guard-does-not-repeat-a-notification-on-replay~1
  # Covers: req~skip-side-effects-on-replay~1
  # Covers: uc~composition.replay-guard~1
  Scenario: Do not repeat a notification on replay
    Given handler "notifyCustomer" of "MoneyDeposited" is marked to skip on replay and has notified "anna" once
    When processor "customer-notifier" is reset and replays every event
    Then "anna" is not notified again

  @id:scn~composition.replay-guard-recomputes-derived-tables-on-replay~1
  # Covers: req~skip-side-effects-on-replay~1
  # Covers: uc~composition.replay-guard~1
  Scenario: Recompute derived tables on replay
    Given processor "account-summary" without the marker
    When it is reset and replays every event
    Then its table equals the one built the first time
