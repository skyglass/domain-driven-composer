@pending
Feature: log-entry-formatter
  A producer submits writes, and the log stores each one in the format that keeps every database the same: canonical
  SQL when the write is proven the same everywhere, or the rows the reference changed.

  Background:
    Given the administrator set journal.log-format to "MIXED"
    And table SALES.ORDERS has the primary key ID and table SALES.ORDER_SCORES has the primary key ORDER_ID

  @id:scn~write-intake.log-entry-formatter-stores-a-proven-write-as-sql~1
  # Covers: req~log-format~1
  # Covers: uc~write-intake.log-entry-formatter~1
  Scenario: Store a write that is proven the same everywhere as canonical SQL
    When the producer submits "UPDATE SALES.ORDERS SET STATUS = 'shipped' WHERE ID = 7"
    Then the log transaction holds the statement in the format "STATEMENT"

  @id:scn~write-intake.log-entry-formatter-stores-a-captured-write-as-rows~1
  # Covers: req~log-format~1
  # Covers: uc~write-intake.log-entry-formatter~1
  Scenario: Store a write that can only be captured as the rows the reference changed
    When the producer submits a write whose values the reference computes once, such as a score over many orders
    Then the log transaction holds the statement in the format "ROW", with each changed row and its schema version
    And no database evaluates the statement again

  @id:scn~write-intake.log-entry-formatter-keeps-sql-and-rows-of-one-transaction-in-order~1
  # Covers: req~log-format~1
  # Covers: uc~write-intake.log-entry-formatter~1
  Scenario: Keep the SQL and the rows of one transaction over several tables in order
    When the producer submits the transaction "UPDATE SALES.ORDERS SET STATUS = 'scored' WHERE ID = 7" and a captured write to SALES.ORDER_SCORES
    Then the log transaction holds statement 1 in the format "STATEMENT" and statement 2 in the format "ROW", in that order
    And every database applies both in one transaction, or neither

  @id:scn~write-intake.log-entry-formatter-refuses-a-transaction-over-the-row-limit~1
  # Covers: req~log-format~1
  # Covers: uc~write-intake.log-entry-formatter~1
  Scenario: Refuse a captured transaction over the row limit
    Given the administrator set journal.row-log.max-rows-per-transaction to 1000
    When the producer submits a captured write that changes 1001 rows
    Then the submission is refused with 422 and the reason "ROW_LIMIT_EXCEEDED"

  @id:scn~write-intake.log-entry-formatter-refuses-rows-for-a-table-without-a-key~1
  # Covers: req~log-format~1
  # Covers: uc~write-intake.log-entry-formatter~1
  Scenario: Refuse a write to a table without a key that could only be stored as rows
    Given table SALES.EVENTS has no primary key
    When the producer submits a write to SALES.EVENTS that could only be stored as rows
    Then the submission is refused with 422 and the reason "ROWS_NOT_NAMED"
    And the answer says to add a primary key or to turn on journal.require-key
