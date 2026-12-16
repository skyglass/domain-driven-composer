@pending
Feature: feed-card-authorizations-asynchronously
  "payments-feed" must be able to write its card authorizations into the schema "card_feed" asynchronously, answered once they are durable in the gateway's write log; Ben's report must read them after the apply, and a row with a broken amount must become a dead letter for Ada while the later rows are applied.

  @component
  @id:scn~rewind-bank.answers-card-authorizations-before-the-apply~1
  # Covers: req~rewind-bank.feed-card-authorizations-asynchronously~1
  Scenario: Answers Card Authorizations before the Apply
    When "payments-feed" writes 100 card authorizations into "card_feed" with "/* sgc: async */"
    Then each is answered with "INSERT 0 0" and a transaction ID before PostgreSQL has its row

  @component
  @id:scn~rewind-bank.reports-card-authorizations-after-the-apply~1
  # Covers: req~rewind-bank.feed-card-authorizations-asynchronously~1
  Scenario: Reports Card Authorizations after the Apply
    When the gateway applied the log of "card_feed"
    Then Ben's report reads all 100 authorizations, applied in fewer commits than authorizations

  @component
  @id:scn~rewind-bank.parks-an-authorization-with-a-broken-amount~1
  # Covers: req~rewind-bank.feed-card-authorizations-asynchronously~1
  Scenario: Parks an Authorization with a Broken Amount
    When "payments-feed" writes an authorization whose amount breaks a check of "card_feed", and two more after it
    Then Ada finds it in the dead letters with PostgreSQL's SQLSTATE and message, and Ben's report reads the two later ones
    And "payments-feed" gets a notice of warning code "W-SGC-97" naming it on its next statement
