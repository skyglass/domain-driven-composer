@pending
Feature: migration-write-holder
  Drain and hold every request of a schema while it migrates.

  @id:scn~write-intake.migration-write-holder-answers-every-request-of-the-schema-with-503~2
  # Covers: req~safe-ddl~5
  # Covers: uc~write-intake.migration-write-holder~1
  Scenario: Answer every request of a migrating schema with 503
    Given owner "orders-service" uploaded release "8" of schema "SALES", and the migration holds the schema
    When client "billing-service" reads table "SALES.INVOICES", which no script of release "8" touches
    And client "billing-service" writes to table "SALES.ORDERS"
    Then both requests are refused with 503 "SCHEMA_MIGRATION_IN_PROGRESS" and a Retry-After
    And nothing is appended

  @id:scn~write-intake.migration-write-holder-finishes-requests-analyzed-before-the-upload~1
  # Covers: req~safe-ddl~5
  # Covers: uc~write-intake.migration-write-holder~1
  Scenario: Finish the requests that were being analyzed when the migration started
    Given client "billing-service" on release "7" is submitting a write to table "SALES.ORDERS"
    When owner "orders-service" uploads release "8" of schema "SALES" before that write is appended
    Then the write is acknowledged before the barrier of release "8"
    And it is applied on the reference before any script of release "8" runs

  @id:scn~write-intake.migration-write-holder-checks-a-statement-analyzed-for-an-older-release-again~1
  # Covers: req~safe-ddl~5
  # Covers: uc~write-intake.migration-write-holder~1
  Scenario: Check a statement analyzed for an older release again against the new one
    Given a write of client "billing-service" to table "SALES.ORDERS" was analyzed for release "7"
    And the barrier of release "8" of schema "SALES" was committed before that write
    When the write reaches the log
    Then it is checked again against release "8"
    And it is appended, because it still fits the table

  @id:scn~write-intake.migration-write-holder-answers-a-retry-of-an-earlier-acknowledgement~1
  # Covers: req~safe-ddl~5
  # Covers: uc~write-intake.migration-write-holder~1
  Scenario: Answer a retry of a write acknowledged before the migration with its acknowledgement
    Given client "billing-service" on release "7" got an acknowledgement for idempotency key "inv-41" before the barrier
    And the migration to release "8" holds schema "SALES"
    When client "billing-service" retries the write with idempotency key "inv-41"
    Then it receives the original acknowledgement
