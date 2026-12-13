@pending
Feature: transaction-partition-resolver
  A producer submits a logged transaction whose partition is resolved from
  its configured journal partition columns or is sent to the global log.

  @id:scn~write-intake.transaction-partition-resolver-resolves-configured-partition-value~1
  # Covers: req~resolve-transaction-partition~1
  # Covers: uc~write-intake.transaction-partition-resolver~1
  Scenario: Resolve an ordered configured partition value
    Given SALES.ORDERS has configured journal partition columns REGION and ORDER_NO
    When the producer submits an insert for REGION "EU" and ORDER_NO 42
    Then the transaction partition value is "EU", 42

  @id:scn~write-intake.transaction-partition-resolver-routes-an-unrecognized-table-globally~1
  # Covers: req~resolve-transaction-partition~1
  # Covers: uc~write-intake.transaction-partition-resolver~1
  Scenario: Resolve an unrecognized table to the global log
    When the producer submits a statement whose main table is unrecognized
    Then the transaction partition value is null
