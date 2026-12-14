Feature: repeated-refusal-alerter
  The operator is alerted once when one client is refused again and again within a minute.

  @id:scn~access.repeated-refusal-alerter-alerts-once-on-repeated-refusals~1
  # Covers: req~client-authorization~1
  # Covers: uc~access.repeated-refusal-alerter~1
  # Needs: at
  Scenario: Alert once when one client is refused 20 times within a minute
    Given client "reports-script" does not hold "ddc-gateway-client"
    When client "reports-script" is refused 20 times within a minute
    Then the gateway warns once with an error code that names client "reports-script"
    And the counter "ddc.gateway.login.repeated-refusals" is 1
