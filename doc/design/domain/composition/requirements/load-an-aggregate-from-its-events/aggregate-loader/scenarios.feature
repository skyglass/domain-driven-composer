@pending
Feature: aggregate-loader
  A client application must load an aggregate through its generated domain repository, rebuilt from the events of its stream in version order; an unknown identity must load as absent.

  @id:scn~composition.aggregate-loader-rebuilds-an-aggregate-from-its-events~1
  # Covers: req~load-an-aggregate-from-its-events~1
  # Covers: uc~composition.aggregate-loader~1
  Scenario: Rebuild an aggregate from its events
    Given stream "acc-42" holds "AccountOpened" with balance 120 and "AccountFrozen"
    When the client application loads account "acc-42"
    Then the account has balance 120, status "FROZEN", and version 2

  @id:scn~composition.aggregate-loader-loads-an-unknown-aggregate-as-absent~1
  # Covers: req~load-an-aggregate-from-its-events~1
  # Covers: uc~composition.aggregate-loader~1
  Scenario: Load an unknown aggregate as absent
    When the client application loads account "acc-404"
    Then no account is returned
