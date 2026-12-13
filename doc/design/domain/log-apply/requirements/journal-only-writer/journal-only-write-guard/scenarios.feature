@pending
Feature: journal-only-write-guard
  A client submits SQL through its driver over PostgreSQL's protocol. A logged transaction reads only tables in
  the logged scope, because a table outside it may differ on every database.

  Background:
    Given the transaction log head is at position 41
    And the default schema of the submission is "SALES"

  @id:scn~write-intake.journal-only-write-guard-enforces-journal-only-writer-boundary~2
  # Covers: req~journal-only-writer~1
  # Covers: uc~write-intake.journal-only-write-guard~1
  Scenario: Reject an unapproved external read from a logged transaction
    Given client "orders-service" is authenticated with role DDC_GATEWAY_PRODUCER
    And table STAGING.LOAD exists outside the logged scope
    When the client loads SALES.ORDERS with "INSERT INTO SALES.ORDERS SELECT * FROM STAGING.LOAD"
    Then the submission is refused with reason "CONFIGURATIONS_MIXED" naming STAGING
    And the transaction log head is still at position 41
