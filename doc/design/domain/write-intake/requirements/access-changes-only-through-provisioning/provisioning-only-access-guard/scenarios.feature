@pending
Feature: provisioning-only-access-guard
  A client submits SQL through its driver over PostgreSQL's protocol. A statement that changes users, roles,
  privileges, or connections is refused, because access changes only through provisioning, and the refusal never
  repeats its text.

  Background:
    Given the transaction log head is at position 41
    And the default schema of the submission is "SALES"

  @id:scn~write-intake.provisioning-only-access-guard-rejects-a-system-statement~2
  # Covers: req~access-changes-only-through-provisioning~1
  # Covers: uc~write-intake.provisioning-only-access-guard~1
  Scenario: Reject a grant sent through the gateway
    Given client "orders-service" is authenticated with role DDC_GATEWAY_PRODUCER
    When the client sends the access change "GRANT SELECT ON SALES.ORDERS TO REPORTING"
    Then the submission is refused with reason "SYSTEM_STATEMENT_NOT_ACCEPTED"
    And the transaction log head is still at position 41

  @id:scn~write-intake.provisioning-only-access-guard-rejects-a-transaction-holding-a-system-statement~2
  # Covers: req~access-changes-only-through-provisioning~1
  # Covers: uc~write-intake.provisioning-only-access-guard~1
  Scenario: Reject a whole transaction that holds a system statement
    Given client "orders-service" is authenticated with role DDC_GATEWAY_PRODUCER
    When the client submits a transaction of "INSERT INTO SALES.ORDERS (ID, STATUS) VALUES (1, 'new')" and the access change "CREATE USER BOB IDENTIFIED BY \"s3cret\""
    Then the submission is refused with reason "SYSTEM_STATEMENT_NOT_ACCEPTED"
    And the answer does not contain "s3cret"
    And the transaction log head is still at position 41
