@pending
Feature: migration-hold-lifter
  Accept requests again after a migration, from every client alike, also from one still on the older release.

  @id:scn~write-intake.migration-hold-lifter-accepts-writes-again~1
  # Covers: req~safe-ddl~5
  # Covers: uc~write-intake.migration-hold-lifter~1
  Scenario: Accept writes again after a migration
    Given a migration of table "SALES.ORDERS" appended its markers
    When the hold is lifted
    Then writes to table "SALES.ORDERS" are accepted again

  @id:scn~write-intake.migration-hold-lifter-resumes-every-client-also-on-an-older-release~1
  # Covers: req~safe-ddl~5
  # Covers: uc~write-intake.migration-hold-lifter~1
  Scenario Outline: Resume every client, also one still on the older release
    Given the migration of schema "SALES" to release "8" appended its markers, and the hold is lifted
    When client "<client>" on release "<release>" writes to table "SALES.ORDERS"
    Then the write is answered "<answer>"

    Examples:
      | client          | release | answer                          |
      | orders-service  | 8       | acknowledged                    |
      | billing-service | 8       | acknowledged                    |
      | billing-service | 7       | acknowledged                    |
      | reports-service | 9       | 503 SCHEMA_RELEASE_NOT_APPLIED  |
