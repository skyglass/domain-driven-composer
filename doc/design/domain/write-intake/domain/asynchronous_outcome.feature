@domain
Feature: Asynchronous Outcome
  A transaction is buffered until its log is applied up to it, then applied or a dead letter.

  @id:scn~domain-asynchronous-outcome_is-buffered-until-its-log-is-applied-up-to-it~1
  # Covers: dom~asynchronous-outcome~1
  # Needs: at
  Scenario: A Transaction Above the Applied Position Is Buffered
    Given the transaction "t-1" at the position 7
    When its log is applied up to the position 6 and nothing is recorded of it
    Then its state is "buffered" without row counts, SQLSTATE, or error code

  @id:scn~domain-asynchronous-outcome_is-applied-with-its-row-counts~1
  # Covers: dom~asynchronous-outcome~1
  # Needs: at
  Scenario: An Applied Transaction Has the Row Count of Each Statement While Its Record Is Kept
    Given the transaction "t-1" at the position 7
    When its log is applied up to the position 7 and its row counts "1,0" are recorded
    Then its state is "applied" with the row counts "1,0"

  @id:scn~domain-asynchronous-outcome_is-applied-without-row-counts-once-its-record-is-gone~1
  # Covers: dom~asynchronous-outcome~1
  # Needs: at
  Scenario: An Applied Transaction Whose Record Is Gone Has No Row Counts
    Given the transaction "t-1" at the position 7
    When its log is applied up to the position 9 and nothing is recorded of it
    Then its state is "applied" without row counts, SQLSTATE, or error code

  @id:scn~domain-asynchronous-outcome_is-a-dead-letter-with-its-sqlstate-and-error-code~1
  # Covers: dom~asynchronous-outcome~1
  # Needs: at
  Scenario: A Refused Transaction Is a Dead Letter With Its SQLSTATE and Error Code
    Given the transaction "t-1" at the position 7
    When its log is applied up to the position 7 and its SQLSTATE "23505" is recorded
    Then its state is "dead letter" with the SQLSTATE "23505" and the error code "W-SGC-97"
