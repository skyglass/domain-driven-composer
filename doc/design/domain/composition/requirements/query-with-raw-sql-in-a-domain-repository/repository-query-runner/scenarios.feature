@pending
Feature: repository-query-runner
  A client application must read with raw SQL of the database in its domain repositories: a query method declares its SQL and its parameters, and the generated implementation runs it through the gateway and maps the rows to the method's result type, also for the state as of a time.

  @id:scn~composition.repository-query-runner-runs-a-declared-sql-query~1
  # Covers: req~query-with-raw-sql-in-a-domain-repository~1
  # Covers: uc~composition.repository-query-runner~1
  Scenario: Run a declared SQL query
    Given the repository declares "SELECT account_id, balance FROM account_state WHERE status = :status" as query "findByStatus"
    And accounts "acc-42" and "acc-43" are opened
    When the client application calls "findByStatus" with status "OPEN"
    Then it gets both accounts with their balances

  @id:scn~composition.repository-query-runner-runs-a-query-as-of-a-time~1
  # Covers: req~query-with-raw-sql-in-a-domain-repository~1
  # Covers: uc~composition.repository-query-runner~1
  Scenario: Run a query as of a time
    Given the repository declares a query on "account_state" with the parameter "asOf" on the validity period
    And account "acc-42" was frozen at 11:00
    When the client application calls it with "asOf" 10:30
    Then account "acc-42" has status "OPEN"
