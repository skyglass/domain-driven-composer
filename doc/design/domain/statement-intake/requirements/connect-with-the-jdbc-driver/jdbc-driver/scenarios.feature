Feature: jdbc-driver
  A Java application or a JDBC tool connects to the gateway with the product's JDBC driver, logs in with its own
  Keycloak token, client secret, or database password, and gets the same answers as from the database's own driver.

  @id:scn~statement-intake.jdbc-driver-connects-a-jdbc-tool-to-the-gateway~1
  # Covers: req~connect-with-the-jdbc-driver~1
  # Covers: uc~statement-intake.jdbc-driver~1
  # Needs: at
  Scenario: Connect a JDBC tool to the gateway
    Given the analyst adds the driver to a JDBC tool with URL "jdbc:ddc://gateway/bank?provider=postgresql"
    When the analyst logs in as "analyst" and reads "account_state"
    Then the tool lists the schemas and returns the balances as from the database

  @id:scn~statement-intake.jdbc-driver-logs-in-with-a-token-through-the-driver~1
  # Covers: req~connect-with-the-jdbc-driver~1
  # Covers: uc~statement-intake.jdbc-driver~1
  # Needs: at
  Scenario: Log in with a token through the driver
    Given the URL has "login=token" and "bank-app" has a token of the realm
    When "bank-app" connects
    Then the driver sends the token and the session runs as the role the token maps to

  @id:scn~statement-intake.jdbc-driver-logs-in-with-its-client-id-and-secret~1
  # Covers: req~connect-with-the-jdbc-driver~1
  # Covers: uc~statement-intake.jdbc-driver~1
  # Needs: at
  Scenario: Log in with the client ID and secret
    Given the URL has "login=client-secret" and "bank-app" passes its client ID and secret as user and password
    When "bank-app" connects
    Then the gateway exchanges them for a token, the session runs as the role the token maps to, and no secret is logged

  @id:scn~statement-intake.jdbc-driver-gives-the-same-answers-as-postgresqls-driver~1
  # Covers: req~connect-with-the-jdbc-driver~1
  # Covers: uc~statement-intake.jdbc-driver~1
  # Needs: at
  Scenario: Get the same answers as PostgreSQL's driver gives on PostgreSQL
    Given the conformance corpus of reads, writes, prepared statements, batches, large results, transactions, metadata, errors, and a second statement while a result is open
    When it runs through PostgreSQL's driver on PostgreSQL and through the driver on the gateway
    Then both give the same rows, column types, update counts, SQLSTATEs, and metadata

  @id:scn~statement-intake.jdbc-driver-keeps-the-options-of-postgresqls-driver~1
  # Covers: req~connect-with-the-jdbc-driver~1
  # Covers: uc~statement-intake.jdbc-driver~1
  # Needs: at
  Scenario: Keep the options of PostgreSQL's driver
    Given a URL with "currentSchema", "ApplicationName", "readOnly", and "defaultRowFetchSize"
    When "bank-app" connects through the driver
    Then each option behaves as in PostgreSQL's driver, and the database session shows "bank-app" as its application name

  @id:scn~statement-intake.jdbc-driver-cancels-a-running-statement-from-another-thread~1
  # Covers: req~connect-with-the-jdbc-driver~1
  # Covers: uc~statement-intake.jdbc-driver~1
  # Needs: at
  Scenario: Cancel a running statement from another thread
    Given "bank-app" runs "SELECT pg_sleep(30)" through the driver
    When another thread cancels the statement
    Then the statement ends with SQLSTATE "57014" and the connection runs the next statement

  @id:scn~statement-intake.jdbc-driver-lets-the-database-refuse-a-role-without-the-grant~1
  # Covers: req~connect-with-the-jdbc-driver~1
  # Covers: uc~statement-intake.jdbc-driver~1
  # Needs: at
  Scenario: Let the database refuse a role without the grant
    Given the role of "analyst" may read "account_state" but not write it
    When the analyst inserts into "account_state" through the driver
    Then PostgreSQL refuses it with SQLSTATE "42501", passed through unchanged, and no row is written

  @id:scn~statement-intake.jdbc-driver-releases-a-result-the-client-stopped-reading~1
  # Covers: req~connect-with-the-jdbc-driver~1
  # Covers: uc~statement-intake.jdbc-driver~1
  # Needs: at
  Scenario: Release a result the client stopped reading
    Given "bank-app" reads the first rows of a result of 5000 rows in autocommit through the driver
    When it reads nothing for longer than the idle cursor timeout
    Then its database session no longer waits in a transaction, and the rest of the rows still come

  @id:scn~statement-intake.jdbc-driver-closes-a-large-result-the-client-stopped-reading~1
  # Covers: req~connect-with-the-jdbc-driver~1
  # Covers: uc~statement-intake.jdbc-driver~1
  # Needs: at
  Scenario: Close a large result the client stopped reading
    Given "bank-app" reads the first rows of a result larger than the idle cursor's limit of bytes through the driver
    When it reads nothing for longer than the idle cursor timeout
    Then its database session no longer waits in a transaction, and the next fetch beyond the rows the driver already holds is refused with SQLSTATE "54000"

  @id:scn~statement-intake.jdbc-driver-fails-over-to-another-gateway-instance~1
  # Covers: req~connect-with-the-jdbc-driver~1
  # Covers: uc~statement-intake.jdbc-driver~1
  # Needs: at
  Scenario: Fail over to another gateway instance
    Given "bank-app" is connected through "gw-1" with URL "jdbc:ddc://gw-1,gw-2/bank?provider=postgresql"
    When "gw-1" stops between two statements
    Then the next statement runs through "gw-2" without an error to "bank-app"
    And a transaction in progress when "gw-1" stopped is reported as failed with SQLSTATE "08006" and a mitigation to retry it

  @id:scn~statement-intake.jdbc-driver-reconnects-to-the-same-address-when-an-instance-drains~1
  # Covers: req~connect-with-the-jdbc-driver~1
  # Covers: uc~statement-intake.jdbc-driver~1
  # Needs: at
  Scenario: Reconnect to the same address when an instance drains
    Given "bank-app" is connected with URL "jdbc:ddc://gateway/bank?provider=postgresql", one address in front of the instances
    When its instance drains between two statements
    Then the driver connects to "gateway" again, and the next statement runs without an error to "bank-app"

  @id:scn~statement-intake.jdbc-driver-never-sends-a-statement-again-after-its-connection-dropped~1
  # Covers: req~connect-with-the-jdbc-driver~1
  # Covers: uc~statement-intake.jdbc-driver~1
  # Needs: at
  Scenario: Never send a statement again after its connection dropped
    Given "bank-app" has sent an insert of a transfer in autocommit through the driver
    When the connection drops before the answer arrives
    Then the insert fails with SQLSTATE "08006" and a mitigation to check whether the transfer was booked before retrying
    And the driver has not sent the insert again, and the next statement runs on a new connection

  @id:scn~statement-intake.jdbc-driver-reconnects-with-a-fresh-token-from-its-supplier~1
  # Covers: req~connect-with-the-jdbc-driver~1
  # Covers: uc~statement-intake.jdbc-driver~1
  # Needs: at
  Scenario: Reconnect with a fresh token from the token supplier
    Given "bank-app" logs in with a token supplier, and its first token expires in 5 seconds
    When the gateway ends the session because the token expired
    Then the next statement runs on a new session with a fresh token from the supplier, without an error to "bank-app"

  @id:scn~statement-intake.jdbc-driver-reports-that-a-fixed-token-expired~1
  # Covers: req~connect-with-the-jdbc-driver~1
  # Covers: uc~statement-intake.jdbc-driver~1
  # Needs: at
  Scenario: Report that a fixed token expired
    Given "bank-app" logs in with a fixed access token that expires in 5 seconds
    When the gateway ends the session because the token expired
    Then the next statement fails with an error code whose mitigation names a token supplier or a client-secret login
