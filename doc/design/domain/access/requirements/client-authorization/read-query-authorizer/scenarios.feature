Feature: read-query-authorizer
  A read runs in the client's own session, as the client's own PostgreSQL role, whose grants decide what it may read.

  Background:
    Given the DBA created role "teller" with a password and its grants on schemas "accounts" and "transfers"

  @id:scn~access.read-query-authorizer-runs-the-read-as-the-client~1
  # Covers: req~client-authorization~1
  # Covers: uc~access.read-query-authorizer~1
  # Needs: at
  Scenario: Run a read as the client's own PostgreSQL role
    When the teller reads "SELECT current_user" through the gateway
    Then the read answers the role "teller"
