@pending
Feature: old-record-purger
  The transaction log's leader purges the gateway's operational records once they are older than the retention, one week by
  default: dead letters of the transaction log's listeners resolved since, and completed publications of the persisted
  domain events. A record that still needs work is never deleted: an open dead letter stays until its listener recovers,
  however old it is. Records that matter only for a time are deleted after a retention of their own, such as
  the administrator actions after one month by default.

  Background:
    Given the retention of operational records is 7 days

  @id:scn~log-operations.old-record-purger-deletes-resolved-dead-letters-after-the-retention~1
  # Covers: req~record-retention~1
  # Covers: uc~log-operations.old-record-purger~1
  Scenario: Delete dead letters resolved longer ago than the retention, and keep open ones however old
    Given these dead letters of journal listeners:
      | listener     | last activity | state    |
      | signing-keys | 9 days ago    | resolved |
      | signing-keys | 2 days ago    | resolved |
      | migrations   | 1 hour ago    | open     |
      | cache        | 9 days ago    | open     |
    When the leader purges the old records
    Then 1 dead letter was deleted
    And these dead letters remain:
      | listener     | state    |
      | signing-keys | resolved |
      | migrations   | open     |
      | cache        | open     |

  @id:scn~log-operations.old-record-purger-deletes-completed-events-after-the-retention~1
  # Covers: req~record-retention~1
  # Covers: uc~log-operations.old-record-purger~1
  Scenario: Delete completed event publications older than the retention, and keep incomplete ones
    When the leader purges the old records
    Then completed event publications older than 7 days were deleted
    And no incomplete event publication was deleted

  @id:scn~log-operations.old-record-purger-deletes-administrator-actions-after-their-retention~1
  # Covers: req~record-retention~1
  # Covers: uc~log-operations.old-record-purger~1
  Scenario: Delete administrator actions older than their own retention
    Given the retention of administrator actions is 30 days
    And administrator actions that ended 31 days ago and 29 days ago
    When the leader purges the old records
    Then 1 administrator action was deleted
    And only the administrator action that ended 29 days ago remains
