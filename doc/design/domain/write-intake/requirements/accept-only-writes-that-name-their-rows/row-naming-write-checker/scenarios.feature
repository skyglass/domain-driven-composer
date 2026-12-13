@pending
Feature: row-naming-write-checker
  A client's write to a schema that accepts only named rows is refused unless it names its rows and values.

  Background:
    Given the transaction log head is at position 41
    And the default schema of the submission is "SALES"
    And client "orders-service" is authenticated with role DDC_GATEWAY_PRODUCER
    And the owner of SALES set it to accept only writes that name their rows

  @id:scn~write-intake.row-naming-write-checker-accepts-a-write-that-names-its-rows~2
  # Covers: req~accept-only-writes-that-name-their-rows~1
  # Covers: uc~write-intake.row-naming-write-checker~1
  Scenario: Accept a write that names its rows and values
    When the client writes to the named-rows schema with "UPDATE SALES.ORDERS SET STATUS = 'shipped' WHERE ID = 7"
    Then the transaction is acknowledged

  @id:scn~write-intake.row-naming-write-checker-refuses-a-write-that-does-not-name-its-rows~2
  # Covers: req~accept-only-writes-that-name-their-rows~1
  # Covers: uc~write-intake.row-naming-write-checker~1
  Scenario: Refuse a write that does not name its rows
    When the client writes to the named-rows schema with "UPDATE SALES.ORDERS SET STATUS = 'late' WHERE STATUS = 'new'"
    Then the submission is refused with reason "ROWS_NOT_NAMED"
    And the transaction log head is still at position 41

  @id:scn~write-intake.row-naming-write-checker-follows-the-setting-of-each-schema~2
  # Covers: req~accept-only-writes-that-name-their-rows~1
  # Covers: uc~write-intake.row-naming-write-checker~1
  Scenario: Refuse the whole transaction for one write that does not name its rows
    When the client writes to the named-rows schema with a transaction of "UPDATE SALES.ORDERS SET STATUS = 'new' WHERE ID = 8" and "UPDATE SALES.ORDERS SET STATUS = 'old' WHERE STATUS = 'new'"
    Then the submission is refused with reason "ROWS_NOT_NAMED"
    And the transaction log head is still at position 41
