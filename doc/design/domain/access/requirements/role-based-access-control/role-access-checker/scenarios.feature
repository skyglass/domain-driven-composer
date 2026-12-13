@pending
Feature: role-based-access-control
  Role-based access control: the minimal scenarios of this crosscutting requirement, which
  cover the requirement and no use case.

  @id:scn~log-operations.skip-failed-log-entry-rejects-operator~1
  # Covers: req~role-based-access-control~2
  # Covers: uc~access.role-access-checker~1
  Scenario: Reject a skip by an auditor, who changes nothing
    Given the transaction log head is at position 20
    And target "primary" is "HALTED" at log position 14 with category "REJECTED"
    And auditor "aria" is authenticated with role DDC_GATEWAY_AUDITOR
    When the caller skips the halted log transaction of target "primary"
    Then the skip response status is 403
    And target "primary" is "HALTED" at log position 14
    And the transaction log head is still at position 20

  @id:scn~write-intake.submit-write-statement-rejects-anonymous-caller~1
  # Covers: req~role-based-access-control~2
  # Covers: uc~access.role-access-checker~1
  Scenario: Reject an anonymous submission
    Given the transaction log head is at position 41
    And the default schema of the submission is "SALES"
    And every submission carries a new correlation ID unless a scenario names one
    And the caller is anonymous
    When the caller submits "INSERT INTO SALES.ORDERS VALUES (4, 'open')"
    Then the submission response status is 401
    And the transaction log head is still at position 41

  @id:scn~write-intake.submit-write-statement-rejects-caller-without-producer-role~1
  # Covers: req~role-based-access-control~2
  # Covers: uc~access.role-access-checker~1
  Scenario: Reject a submission from an operator without the producer role
    Given the transaction log head is at position 41
    And the default schema of the submission is "SALES"
    And every submission carries a new correlation ID unless a scenario names one
    And operator "olga" is authenticated with role DDC_GATEWAY_OPERATOR
    When the caller submits "INSERT INTO SALES.ORDERS VALUES (5, 'open')"
    Then the submission response status is 403
    And the transaction log head is still at position 41

  @pending

  @id:scn~write-intake.submit-write-statement-refuses-a-schema-the-client-has-no-role-for~1
  # Covers: req~role-based-access-control~2
  # Covers: uc~access.role-access-checker~1
  Scenario: Refuse a statement on a schema the client has no role for
    Given the transaction log head is at position 41
    And the default schema of the submission is "SALES"
    And every submission carries a new correlation ID unless a scenario names one
    And producer "reports-script" is authenticated with role DDC_GATEWAY_PRODUCER
    And the producer has no role for schema HR
    When the producer submits "DELETE FROM HR.SALARIES"
    Then the submission response status is 403
    And the rejection reason is "SCHEMA_ACCESS_DENIED"
    And the transaction log head is unchanged

  @pending

  @id:scn~write-intake.submit-write-statement-refuses-what-the-clients-postgresql-user-may-not-run~1
  # Covers: req~role-based-access-control~2
  # Covers: uc~access.role-access-checker~1
  Scenario: Refuse a write that the client's PostgreSQL user has no grant for
    Given the transaction log head is at position 41
    And the default schema of the submission is "SALES"
    And every submission carries a new correlation ID unless a scenario names one
    And producer "orders-service" is authenticated with role DDC_GATEWAY_PRODUCER
    And the producer may write schema SALES, and its PostgreSQL user has only INSERT on SALES.ORDERS
    When the producer submits "DELETE FROM SALES.ORDERS WHERE ID = 1"
    Then the submission response status is 403
    And the rejection reason is "PRIVILEGE_NOT_GRANTED"
    And the transaction log head is unchanged

  @id:scn~log-operations.view-log-status-rejects-anonymous-caller~1
  # Covers: req~role-based-access-control~2
  # Covers: uc~access.role-access-checker~1
  Scenario: Reject an anonymous status request
    Given the caller is anonymous
    When the caller requests the log status
    Then the operations response status is 401

  @id:scn~log-operations.view-log-status-rejects-producer~1
  # Covers: req~role-based-access-control~2
  # Covers: uc~access.role-access-checker~1
  Scenario: Reject a status request from a producer without the operator role
    Given producer "orders-service" is authenticated with role DDC_GATEWAY_PRODUCER
    When the caller requests the log status
    Then the operations response status is 403

  @id:scn~log-apply.replay-transaction-log-rejects-operator~1
  # Covers: req~role-based-access-control~2
  # Covers: uc~access.role-access-checker~1
  Scenario: Reject a replay registration by an auditor, who changes nothing
    Given the log holds positions 1 to 20 with batchable INSERTs, an UPDATE using current values, a DELETE, a MERGE, and a multi-statement transaction
    And log position 21 records that administrator "ada" skipped the log transaction at position 12
    And target "primary" started from an empty schema "SALES" and has applied position 21
    And auditor "aria" is authenticated with role DDC_GATEWAY_AUDITOR
    When the caller registers database "dr" as replay target "dr" with baseline position 0
    Then the registration response status is 403
    And no target "dr" exists

  @id:scn~log-operations.view-apply-history-rejects-producer~1
  # Covers: req~role-based-access-control~2
  # Covers: uc~access.role-access-checker~1
  Scenario: Reject a history request from a producer without the operator role
    Given operator "olga" is authenticated with role DDC_GATEWAY_OPERATOR
    And producer "orders-service" is authenticated with role DDC_GATEWAY_PRODUCER
    When the caller requests the apply history
    Then the operations response status is 403
