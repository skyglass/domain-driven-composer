@pending
Feature: repeated-refusal-alerter
  Alert on repeated refusals of one client.

  @id:scn~log-operations.repeated-refusal-alerter-alerts-on-repeated-refusals~1
  # Covers: req~client-authorization~1
  # Covers: uc~log-operations.repeated-refusal-alerter~1
  Scenario: Alert on repeated refusals of one client
    Given client "reports-script" was refused 20 times in one minute
    When the audit entries are evaluated
    Then an alert names client "reports-script"
