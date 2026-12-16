@domain
Feature: Buffered Registration End
  Decides that a buffered schema's registration ends, once the apply login can no longer use it and its log is applied.

  @id:scn~domain-buffered-registration-end_ends-once-the-log-of-an-unusable-schema-is-applied~1
  # Covers: dom~buffered-registration-end~1
  # Needs: at
  Scenario: A Registration Ends Once the Log of a Schema the Apply Login Cannot Use Is Applied
    Given the apply login cannot use schema "card_feed" of reference "rewind-bank"
    When its applied position is 12 and its log's last position is 12
    Then its registration ends with warning code "W-SGC-119" naming "card_feed" and "rewind-bank"

  @id:scn~domain-buffered-registration-end_waits-for-unapplied-transactions~1
  # Covers: dom~buffered-registration-end~1
  # Needs: at
  Scenario: A Registration Stays While Its Log Holds Unapplied Transactions
    Given the apply login cannot use schema "card_feed" of reference "rewind-bank"
    When its applied position is 10 and its log's last position is 12
    Then its registration stays

  @id:scn~domain-buffered-registration-end_keeps-a-usable-schema~1
  # Covers: dom~buffered-registration-end~1
  # Needs: at
  Scenario: A Registration Stays While the Apply Login May Use Its Schema
    Given the apply login may use schema "card_feed" of reference "rewind-bank"
    When its applied position is 12 and its log's last position is 12
    Then its registration stays
