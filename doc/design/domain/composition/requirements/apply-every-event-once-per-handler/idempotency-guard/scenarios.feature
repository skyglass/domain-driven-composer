@pending
Feature: idempotency-guard
  Delivery must be at least once, and the framework must make every effect happen once: a handler's database effects commit in the same transaction as its processed mark, a handler with an outside effect receives an idempotency key derived from the event and the handler, and every producer (a generated repository, the command gateway, the JDBC driver, an event-sourcing message) carries an idempotency key that the gateway and the database honor on a resend; a handler that declares neither is refused at build time.

  @id:scn~composition.idempotency-guard-handles-a-redelivered-event-once~1
  # Covers: req~apply-every-event-once-per-handler~1
  # Covers: uc~composition.idempotency-guard~1
  Scenario: Handle a redelivered event once
    Given handler "writeStatement" of group "statements" wrote its row and its node died before confirming
    When another node gets the event again
    Then the processed mark is found in the same transaction, and no second statement row is written

  @id:scn~composition.idempotency-guard-passes-an-idempotency-key-to-an-outside-effect~1
  # Covers: req~apply-every-event-once-per-handler~1
  # Covers: uc~composition.idempotency-guard~1
  Scenario: Pass an idempotency key to an outside effect
    Given handler "notifyCustomer" declares an outside effect
    When it handles the same event twice
    Then both calls carry the same idempotency key, derived from the event ID and the handler

  @id:scn~composition.idempotency-guard-stores-a-resent-save-once~1
  # Covers: req~apply-every-event-once-per-handler~1
  # Covers: uc~composition.idempotency-guard~1
  Scenario: Store a resent save once
    Given "bank-app" saved a deposit with idempotency key "k-1" and lost the connection before the answer
    When it resends the save with "k-1" through the gateway
    Then one event is stored, and the resend gets the first save's result

  @id:scn~composition.idempotency-guard-refuses-a-handler-without-a-declared-effect~1
  # Covers: req~apply-every-event-once-per-handler~1
  # Covers: uc~composition.idempotency-guard~1
  Scenario: Refuse a handler without a declared effect
    Given an event handler that calls an outside system without declaring an outside effect or taking an idempotency key
    When the developer builds the application
    Then the build fails with an error code that names the handler and the two ways to fix it
