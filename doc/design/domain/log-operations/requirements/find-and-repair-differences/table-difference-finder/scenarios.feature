@pending
Feature: table-difference-finder
  The gateway compares a database's logged tables with the reference's through check entries in the log, which each
  database evaluates by itself at the same position, at the moments a database becomes trusted.

  Background:
    Given target "primary" is the reference database and target "dr" subscribes to it
    And table SALES.ORDERS has the primary key ID

  @id:scn~log-operations.table-difference-finder-checks-after-a-baseline~1
  # Covers: req~find-and-repair-differences~1
  # Covers: uc~log-operations.table-difference-finder~1
  Scenario: Check a new subscriber once its baseline is applied
    Given target "dr" was registered with a baseline and has caught up with the log
    When the check of its logged tables runs
    Then each database stores the counts and checksums of SALES.ORDERS at the same log position
    And target "dr" is verified, and no row value left a database

  @id:scn~log-operations.table-difference-finder-checks-before-a-planned-promotion~1
  # Covers: req~find-and-repair-differences~1
  # Covers: uc~log-operations.table-difference-finder~1
  Scenario: Hold a planned promotion until its check passes
    Given the administrator asks to promote target "dr" while the reference is reachable
    When the check finds that SALES.ORDERS differs on "dr"
    Then the promotion waits, and SALES.ORDERS on "dr" is blocked as "DIVERGED" and repaired from the reference
    And the promotion continues once the check passes

  @id:scn~log-operations.table-difference-finder-checks-on-demand~1
  # Covers: req~find-and-repair-differences~1
  # Covers: uc~log-operations.table-difference-finder~1
  Scenario: Check a table when an administrator asks
    When the administrator asks to check SALES.ORDERS on "dr"
    Then the result says "MATCHED" or names the differing chunks, without row values
    And a database that could not store its result is reported as "NOT_COMPARED", never as matching

  @id:scn~log-operations.table-difference-finder-leaves-a-table-without-a-key-alone~1
  # Covers: req~find-and-repair-differences~1
  # Covers: uc~log-operations.table-difference-finder~1
  Scenario: Leave a table without a key unchecked unless an administrator chose how
    Given table SALES.EVENTS has no primary key, and nobody chose a key or a whole-table check for it
    When the check of the logged tables runs
    Then SALES.EVENTS is not compared, and the alert of a table without a key is raised

  @id:scn~log-operations.table-difference-finder-checks-client-schemas-but-no-sandbox~1
  # Covers: req~find-and-repair-differences~1
  # Covers: uc~log-operations.table-difference-finder~1
  Scenario: Check a client's replicated schema, and never an independent sandbox
    Given client "orders-service" has a replicated schema and an independent sandbox
    When the check of the logged tables runs
    Then the tables of the replicated schema are compared on every database
    And the sandbox is not compared
