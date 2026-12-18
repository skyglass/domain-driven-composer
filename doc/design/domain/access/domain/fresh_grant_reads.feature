@domain
Feature: Fresh Grant Reads
  Bounds the catalog reads that decide a refused asynchronous write again.

  @id:scn~domain-fresh-grant-reads_reads-a-schema-once-per-interval~1
  # Covers: dom~fresh-grant-reads~1
  # Needs: at
  Scenario: A Schema Is Read at Most Once per Interval
    Given fresh grant reads at most once per 1000 milliseconds
    When schema "card_feed" asks for a read at milliseconds 0, 400, 999
    Then a read starts at millisecond 0 only

  @id:scn~domain-fresh-grant-reads_reads-again-after-the-interval~1
  # Covers: dom~fresh-grant-reads~1
  # Needs: at
  Scenario: A Schema Is Read Again After the Interval
    Given fresh grant reads at most once per 1000 milliseconds
    When schema "card_feed" asks for a read at milliseconds 0, 500, 1000, 1500, 2100
    Then a read starts at milliseconds 0, 1000, 2100

  @id:scn~domain-fresh-grant-reads_bounds-each-schema-alone~1
  # Covers: dom~fresh-grant-reads~1
  # Needs: at
  Scenario: Each Schema Is Bounded Alone
    Given fresh grant reads at most once per 1000 milliseconds
    When schema "card_feed" asks for a read at millisecond 0
    And schema "transfers" asks for a read at millisecond 10
    Then a read starts at milliseconds 0, 10
