@pending
Feature: durable-log-appender
  A client's transaction is acknowledged only after the transaction log stored it durably: an acknowledged entry survives every
  restart, the transaction log keeps its order without gaps, and a corrupted entry stops every reader before it is applied.

  @pending
  # Runs with replicate-the-journals-references-with-embedded-multi-raft, which proves it with two instances.
  @id:scn~write-intake.durable-log-appender-orders-concurrent-submissions~1
  # Covers: req~durable-ordered-transaction-log~2
  # Covers: uc~write-intake.durable-log-appender~1
  Scenario: Order concurrent submissions from two instances without gaps
    Given the transaction log head is at position 41
    And client "orders-service" is authenticated with role SGC_GATEWAY_PRODUCER
    When the client submits 3 statements through instance "api-1" and 3 statements through instance "api-2" at the same time
    Then the log holds positions 42 to 47 without gaps
    And the positions follow the commit order of the 6 submissions

  @id:scn~write-intake.durable-log-appender-keeps-acknowledged-entries-after-restart~2
  # Covers: req~durable-ordered-transaction-log~2
  # Covers: uc~write-intake.durable-log-appender~1
  Scenario: Keep acknowledged entries when every instance restarts
    Given client "orders-service" had 3 transactions acknowledged with log "GLOBAL"
    When every service instance restarts
    Then the log still holds those 3 transactions in the same order and with the same content

  @id:scn~write-intake.durable-log-appender-detects-corrupted-entry~1
  # Covers: req~durable-ordered-transaction-log~2
  # Covers: uc~write-intake.durable-log-appender~1
  Scenario: Detect a corrupted log entry
    Given the log holds positions 1 to 41
    And the transaction log file record of log position 40 was modified outside the service
    When the log is read from position 39
    Then reading stops at log position 40 with error "CORRUPTED_ENTRY"
    And the error contains no SQL text or parameters
