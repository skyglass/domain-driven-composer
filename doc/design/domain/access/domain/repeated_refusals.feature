@domain
Feature: Repeated Refusals
  Tells once when one client is refused again and again within a window.

  @id:scn~domain-repeated-refusals_alerts-once-at-the-threshold~1
  # Covers: dom~repeated-refusals~1
  # Needs: at
  Scenario: The Threshold Raises the Alert Once Within the Window
    Given refusals are counted up to 3 within 60 seconds
    When client "a" is refused at seconds 0, 10, 20, 30
    Then the alert is raised at second 20 only

  @id:scn~domain-repeated-refusals_forgets-old-refusals~1
  # Covers: dom~repeated-refusals~1
  # Needs: at
  Scenario: A Refusal Older Than the Window No Longer Counts
    Given refusals are counted up to 3 within 60 seconds
    When client "a" is refused at seconds 0, 30, 61, 95
    Then no alert is raised

  @id:scn~domain-repeated-refusals_alerts-again-after-the-window~1
  # Covers: dom~repeated-refusals~1
  # Needs: at
  Scenario: A Client Still Refused After the Window Raises the Alert Again
    Given refusals are counted up to 2 within 60 seconds
    When client "a" is refused at seconds 0, 1, 30, 62, 63
    Then the alert is raised at seconds 1, 62

  @id:scn~domain-repeated-refusals_counts-each-client-alone~1
  # Covers: dom~repeated-refusals~1
  # Needs: at
  Scenario: Each Client Is Counted Alone
    Given refusals are counted up to 2 within 60 seconds
    When client "a" is refused at second 0
    And client "b" is refused at second 1
    Then no alert is raised
