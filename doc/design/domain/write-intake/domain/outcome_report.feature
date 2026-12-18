@domain
Feature: Outcome Report
  A wait is a short interval, at most the read-your-writes timeout.

  @id:scn~domain-outcome-report_reads-a-wait-up-to-the-longest~1
  # Covers: dom~outcome-report~1
  # Needs: at
  Scenario Outline: A Wait Is Read Up to the Longest Wait
    Given the longest wait is 5 seconds
    When the client asks to wait "<wait>"
    Then the gateway waits <millis> milliseconds

    Examples:
      | wait         | millis |
      | 500 ms       | 500    |
      | 2 s          | 2000   |
      | 3 seconds    | 3000   |
      | 1 min        | 5000   |

  @id:scn~domain-outcome-report_refuses-a-wait-that-is-no-interval~1
  # Covers: dom~outcome-report~1
  # Needs: at
  Scenario Outline: A Wait That Is No Interval Is Refused
    Given the longest wait is 5 seconds
    When the client asks to wait "<wait>"
    Then the wait is refused with SQLSTATE "22007" and error code "E-SGC-133"

    Examples:
      | wait    |
      | soon    |
      | -1 s    |
      | 1.5 s   |
