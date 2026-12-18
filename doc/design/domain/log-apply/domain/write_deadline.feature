@domain
Feature: Write Deadline
  Decides whether an asynchronous write may still be applied.

  @id:scn~domain-write-deadline_passes-after-the-acceptance-time-plus-the-duration~1
  # Covers: dom~write-deadline~1
  # Needs: at
  Scenario Outline: A Deadline Passes After the Acceptance Time Plus Its Duration
    Given a write accepted at 12:00:00.000 with the deadline "<deadline>"
    When the apply starts at <applied>
    Then the write is <decision>

    Examples:
      | deadline | applied      | decision                                                              |
      | 5 s      | 12:00:04.999 | applied                                                               |
      | 5 s      | 12:00:05.000 | applied                                                               |
      | 5 s      | 12:00:05.001 | kept as a dead letter with SQLSTATE "57014" and error code "W-SGC-139" |
      |          | 13:00:00.000 | applied                                                               |
