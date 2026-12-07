@pending
Feature: jdbc-driver
  A Java application or a JDBC tool must be able to connect to the gateway with the product's JDBC driver: one URL that lists several gateway instances, password or token login, failover to another instance, and the event-sourcing messages of the gateway, while the database-specific work is delegated to the plugin's own driver.

  @id:scn~statement-intake.jdbc-driver-connects-a-jdbc-tool-to-the-gateway~1
  # Covers: req~connect-with-the-jdbc-driver~1
  # Covers: uc~statement-intake.jdbc-driver~1
  Scenario: Connect a JDBC tool to the gateway
    Given the analyst adds the driver to a JDBC tool with URL "jdbc:ddc://gw-1:5432,gw-2:5432/bank"
    When the analyst logs in as "analyst" and reads "account_state"
    Then the tool lists the schemas and returns the balances as from the database

  @id:scn~statement-intake.jdbc-driver-fails-over-to-another-gateway-instance~1
  # Covers: req~connect-with-the-jdbc-driver~1
  # Covers: uc~statement-intake.jdbc-driver~1
  Scenario: Fail over to another gateway instance
    Given "bank-app" is connected through "gw-1"
    When "gw-1" stops
    Then the next connection goes to "gw-2" and a transaction in progress is reported as failed with a mitigation to retry

  @id:scn~statement-intake.jdbc-driver-logs-in-with-a-token-through-the-driver~1
  # Covers: req~connect-with-the-jdbc-driver~1
  # Covers: uc~statement-intake.jdbc-driver~1
  Scenario: Log in with a token through the driver
    Given the URL has "login=token" and the client has a Keycloak token
    When "bank-app" connects
    Then the driver sends the token and the session runs as the mapped role
