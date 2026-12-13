@pending
Feature: read-query-authorizer
  Run a read as the client's PostgreSQL user.

  @id:scn~access.read-query-authorizer-runs-the-read-as-the-client~1
  # Covers: req~client-authorization~1
  # Covers: uc~access.read-query-authorizer~1
  Scenario: Run a read as the client's PostgreSQL user
    Given client "reports-script" has role "READER" on schema "SALES"
    When the client sends a query on schema "SALES"
    Then the query runs in the client's own session, as the client's PostgreSQL user
