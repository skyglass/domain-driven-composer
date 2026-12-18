@pending
Feature: write-the-card-feed-from-three-clients
  Rewind Bank's three clients must each be able to write into the schema "card_feed" synchronously and asynchronously through the gateway, each with its own driver and login.

  @component
  @id:scn~rewind-bank.writes-the-card-feed-from-every-client~1
  # Covers: req~rewind-bank.write-the-card-feed-from-three-clients~1
  Scenario Outline: Writes the Card Feed from Every Client
    When <client> writes one card authorization into "card_feed" synchronously and one with "/* sgc: async */"
    Then the synchronous one is answered with "INSERT 0 1", the asynchronous one with "INSERT 0 0" and "W-SGC-96"
    And <client> sees the asynchronous one as applied with "SHOW GATEWAY OUTCOME"

    Examples:
      | client                                  |
      | "payments-feed" in Java                 |
      | the reconciliation script in Python     |
      | the settlement tool in Go               |
