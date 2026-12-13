@pending
Feature: protect-log-data-at-rest
  Protect log data at rest: the minimal scenarios of this crosscutting requirement, which
  cover the requirement and no use case.

  @id:scn~write-intake.submit-write-statement-encrypts-log-data~1
  # Covers: req~protect-log-data-at-rest~1
  # Covers: uc~transaction-log.log-data-encryptor~1
  Scenario: Store SQL text and parameters encrypted
    Given the transaction log head is at position 41
    And the default schema of the submission is "SALES"
    And every submission carries a new correlation ID unless a scenario names one
    And producer "orders-service" is authenticated with role DDC_GATEWAY_PRODUCER
    When the producer submits "UPDATE SALES.ORDERS SET SECRET_NOTE = ? WHERE ID = 7" with parameters VARCHAR "top secret"
    Then the transaction log file record of log position 42 contains neither "SECRET_NOTE" nor "top secret"
    And the service log contains neither "SECRET_NOTE" nor "top secret"
