@pending
Feature: grant-snapshot-refresher
  The leader reads every registered client's grants from PostgreSQL and records them in the transaction log; every instance
  decides from the recorded grants, without reading PostgreSQL.

  @id:scn~access.grant-snapshot-refresher-records-the-grants-for-every-instance~1
  # Covers: req~client-authorization~1
  # Covers: uc~access.grant-snapshot-refresher~1
  Scenario: Record the grants so that every instance decides from them
    Given client "orders-service" has the PostgreSQL grant INSERT on "SALES.ORDERS"
    When the leader refreshes the grant snapshot
    Then another instance finds that client "orders-service" holds INSERT on "SALES.ORDERS", without reading PostgreSQL

  @id:scn~access.grant-snapshot-refresher-records-unchanged-grants-once~1
  # Covers: req~client-authorization~1
  # Covers: uc~access.grant-snapshot-refresher~1
  Scenario: Record unchanged grants once and only the time of the next refresh
    Given client "orders-service" has the PostgreSQL grant INSERT on "SALES.ORDERS"
    And the leader refreshed the grant snapshot 1 minute ago
    When the leader refreshes the grant snapshot
    Then the transaction log holds the grants recorded 1 minute ago, refreshed now

  @id:scn~access.grant-snapshot-refresher-keeps-the-snapshot-when-postgresql-cannot-be-read~1
  # Covers: req~client-authorization~1
  # Covers: uc~access.grant-snapshot-refresher~1
  Scenario: Keep the grant snapshot when PostgreSQL cannot be read
    Given client "orders-service" has the PostgreSQL grant INSERT on "SALES.ORDERS"
    And the leader refreshed the grant snapshot 2 minutes ago
    When the refresh cannot read the grants from PostgreSQL
    Then the refresh fails and the transaction log holds the grants refreshed 2 minutes ago

  @id:scn~access.grant-snapshot-refresher-follows-the-recorded-grants-on-a-starting-instance~1
  # Covers: req~client-authorization~1
  # Covers: uc~access.grant-snapshot-refresher~1
  Scenario: A starting instance decides from the recorded grants
    Given client "orders-service" has the PostgreSQL grant INSERT on "SALES.ORDERS"
    And the leader refreshed the grant snapshot 1 minute ago
    When the transaction log of a starting instance becomes ready
    Then the starting instance finds that client "orders-service" holds INSERT on "SALES.ORDERS", without reading PostgreSQL
