@pending
Feature: jdbc-driver
  A Java application or a JDBC tool connects to the gateway with the product's JDBC driver, logs in with its own
  Keycloak token, client secret, or database password, and gets the same answers as from the database's own driver.

  @id:scn~statement-intake.jdbc-driver-connects-with-only-the-driver-jar-replaced~1
  # Covers: req~connect-with-the-jdbc-driver~1
  # Covers: uc~statement-intake.jdbc-driver~1
  Scenario: Connect with only the driver jar replaced
    Given "bank-app" connects with "jdbc:postgresql://gateway/bank" and its database password through PostgreSQL's driver
    When it replaces PostgreSQL's driver jar with "ddc-jdbc-postgresql" and points the URL's host at the gateway's WebSocket port
    Then it logs in as its own role and runs its statements unchanged

  @id:scn~statement-intake.jdbc-driver-connects-a-jdbc-tool-to-the-gateway~1
  # Covers: req~connect-with-the-jdbc-driver~1
  # Covers: uc~statement-intake.jdbc-driver~1
  Scenario: Connect a JDBC tool to the gateway
    Given the analyst adds the driver to a JDBC tool with URL "jdbc:ddc://gateway/bank?provider=postgresql"
    When the analyst logs in as "analyst" and reads "account_state"
    Then the tool lists the schemas and returns the balances as from the database

  @id:scn~statement-intake.jdbc-driver-logs-in-with-a-token-through-the-driver~1
  # Covers: req~connect-with-the-jdbc-driver~1
  # Covers: uc~statement-intake.jdbc-driver~1
  Scenario: Log in with a token through the driver
    Given the URL has "login=token" and "bank-app" has a token of the realm
    When "bank-app" connects
    Then the driver sends the token and the session runs as the role the token maps to

  @id:scn~statement-intake.jdbc-driver-logs-in-with-its-client-id-and-secret~1
  # Covers: req~connect-with-the-jdbc-driver~1
  # Covers: uc~statement-intake.jdbc-driver~1
  Scenario: Log in with the client ID and secret
    Given the URL has "login=client-secret" and "bank-app" passes its client ID and secret as user and password
    When "bank-app" connects
    Then the gateway exchanges them for a token, the session runs as the role the token maps to, and no secret is logged

  @id:scn~statement-intake.jdbc-driver-gives-the-same-answers-as-postgresqls-driver~1
  # Covers: req~connect-with-the-jdbc-driver~1
  # Covers: uc~statement-intake.jdbc-driver~1
  Scenario: Get the same answers as PostgreSQL's driver gives on PostgreSQL
    Given the conformance corpus of reads, writes, prepared statements, batches, large results, transactions, metadata, errors, and a second statement while a result is open
    When it runs through PostgreSQL's driver on PostgreSQL and through the driver on the gateway
    Then both give the same rows, column types, update counts, warnings, SQLSTATEs, and metadata

  @id:scn~statement-intake.jdbc-driver-keeps-the-options-of-postgresqls-driver~1
  # Covers: req~connect-with-the-jdbc-driver~1
  # Covers: uc~statement-intake.jdbc-driver~1
  Scenario: Keep the options of PostgreSQL's driver
    Given a URL with "currentSchema", "ApplicationName", "readOnly", and "defaultRowFetchSize"
    When "bank-app" connects through the driver
    Then each option behaves as in PostgreSQL's driver, and the database session shows "bank-app" as its application name

  @id:scn~statement-intake.jdbc-driver-cancels-a-running-statement-from-another-thread~1
  # Covers: req~connect-with-the-jdbc-driver~1
  # Covers: uc~statement-intake.jdbc-driver~1
  Scenario: Cancel a running statement from another thread
    Given "bank-app" runs "SELECT pg_sleep(30)" through the driver
    When another thread cancels the statement
    Then the statement ends with SQLSTATE "57014" and the connection runs the next statement

  @id:scn~statement-intake.jdbc-driver-lets-the-database-refuse-a-role-without-the-grant~1
  # Covers: req~connect-with-the-jdbc-driver~1
  # Covers: uc~statement-intake.jdbc-driver~1
  Scenario: Let the database refuse a role without the grant
    Given the role of "analyst" may read "account_state" but not write it
    When the analyst inserts into "account_state" through the driver
    Then PostgreSQL refuses it with SQLSTATE "42501", passed through unchanged, and no row is written

  @pending
  @id:scn~statement-intake.jdbc-driver-fails-over-to-another-gateway-instance~1
  # Covers: req~connect-with-the-jdbc-driver~1
  # Covers: uc~statement-intake.jdbc-driver~1
  Scenario: Fail over to another gateway instance
    Given "bank-app" is connected through "gw-1" with URL "jdbc:ddc://gw-1,gw-2/bank?provider=postgresql"
    When "gw-1" stops
    Then the next connection goes to "gw-2" and a transaction in progress is reported as failed with a mitigation to retry
