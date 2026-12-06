@pending
Feature: open-the-bank-in-a-jdbc-tool
  An analyst must be able to open Rewind Bank in a JDBC tool through the product's JDBC driver and read accounts, transfers, history, and dead letters with SQL, as of any time.

  @component
  @id:scn~rewind-bank.opens-the-bank-in-a-jdbc-tool~1
  # Covers: req~rewind-bank.open-the-bank-in-a-jdbc-tool~1
  Scenario: Opens the Bank in a Jdbc Tool
    Given CloudBeaver has the product's JDBC driver and the URL "jdbc:ddc://gw-1:5432/bank"
    When the analyst connects with a Keycloak token
    Then the tool shows "account_event", "account_state", "transfer_account_link", "account_pit", and the dead letters

  @component
  @id:scn~rewind-bank.asks-the-tool-for-a-balance-as-it-was~1
  # Covers: req~rewind-bank.open-the-bank-in-a-jdbc-tool~1
  Scenario: Asks the Tool for a Balance as it Was
    When the analyst runs "SELECT balance FROM account_state WHERE account_id = 'acc-42' AND valid @> timestamptz '2026-12-08 09:59'"
    Then the tool shows 100, served by "pg-replica"
