Feature: grant-snapshot-refresher
  The leader reads the grants on the tables of the registered buffered schemas from PostgreSQL's catalog and records
  them in the instance group; every instance decides a client's asynchronous writes from the recorded grants, without
  reading PostgreSQL.

  Background:
    Given the DBA created the schema "card_feed" with the table "card_feed.card_payment" and the role "payments_feed"
    And the gateway has the catalog login of reference "rewind-bank"
    And the schema "card_feed" is registered as buffered on reference "rewind-bank"

  @id:scn~access.grant-snapshot-refresher-records-the-grants-for-every-instance~1
  # Covers: req~client-authorization~1
  # Covers: uc~access.grant-snapshot-refresher~1
  # Needs: at
  Scenario: Record the grants so that every instance decides from them
    Given the DBA granted "payments_feed" INSERT on "card_feed.card_payment"
    When the leader refreshes the grant snapshot
    Then the instance group's grant snapshot lets "payments_feed" insert into "card_feed.card_payment"

  @id:scn~access.grant-snapshot-refresher-records-unchanged-grants-once~1
  # Covers: req~client-authorization~1
  # Covers: uc~access.grant-snapshot-refresher~1
  # Needs: at
  Scenario: Record unchanged grants once and only the time of the next refresh
    Given the DBA granted "payments_feed" INSERT on "card_feed.card_payment"
    And the leader refreshed the grant snapshot
    When the leader refreshes the grant snapshot
    Then the instance group's grant snapshot of "card_feed" keeps its grants, with a newer refresh time

  @id:scn~access.grant-snapshot-refresher-records-a-revoked-grant~1
  # Covers: req~client-authorization~1
  # Covers: uc~access.grant-snapshot-refresher~1
  # Needs: at
  Scenario: Record a revoked grant at the next refresh
    Given the DBA granted "payments_feed" INSERT on "card_feed.card_payment"
    And the leader refreshed the grant snapshot
    And the DBA revoked the INSERT of "payments_feed" on "card_feed.card_payment"
    When the leader refreshes the grant snapshot
    Then the instance group's grant snapshot refuses "payments_feed" an insert into "card_feed.card_payment" with error code "E-SGC-122"

  @id:scn~access.grant-snapshot-refresher-keeps-the-snapshot-when-postgresql-cannot-be-read~1
  # Covers: req~client-authorization~1
  # Covers: uc~access.grant-snapshot-refresher~1
  # Needs: at
  Scenario: Keep the grant snapshot when PostgreSQL's catalog cannot be read
    Given the DBA granted "payments_feed" INSERT on "card_feed.card_payment"
    And the leader refreshed the grant snapshot
    When the refresh cannot read the grants from PostgreSQL
    Then the refresh fails, and the grant snapshot keeps its grants and its earlier refresh time

  @id:scn~access.grant-snapshot-refresher-follows-the-recorded-grants-on-a-starting-instance~1
  # Covers: req~client-authorization~1
  # Covers: uc~access.grant-snapshot-refresher~1
  # Needs: at
  Scenario: A starting instance decides from the recorded grants
    Given the DBA granted "payments_feed" INSERT on "card_feed.card_payment"
    And the leader refreshed the grant snapshot
    When a starting instance restores the instance group's state
    Then the starting instance lets "payments_feed" insert into "card_feed.card_payment", without reading PostgreSQL
