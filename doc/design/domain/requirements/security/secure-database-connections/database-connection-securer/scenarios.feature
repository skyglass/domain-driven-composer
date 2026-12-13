@pending
Feature: secure-database-connections
  Secure PostgreSQL connections: the minimal scenarios of this crosscutting requirement, which cover the requirement and no
  use case.

  @id:scn~log-apply.apply-transaction-log-refuses-an-postgresql-certificate-it-cannot-validate~1
  # Covers: req~secure-database-connections~1
  # Covers: uc~operations.database-connection-securer~1
  Scenario: Refuse a connection whose certificate cannot be validated
    Given an PostgreSQL database whose TLS certificate is neither signed by a trusted CA nor matches the pinned fingerprint
    When the service opens a connection to it outside development
    Then the connection is refused, and no credential was sent

  @id:scn~log-apply.apply-transaction-log-keeps-database-credentials-out-of-every-answer~1
  # Covers: req~secure-database-connections~1
  # Covers: uc~operations.database-connection-securer~1
  Scenario: Keep database credentials out of configuration values, logs, and answers
    Given the database password comes from a mounted secret
    When a connection fails and the failure is logged and answered
    Then neither the log nor the answer contains the password, and the configuration holds only the secret's reference
