@domain
Feature: Client Admission
  Decides whether the identity provider admits a client's account.

  @id:scn~domain-client-admission_admits-an-enabled-account-with-the-role~1
  # Covers: dom~client-admission~1
  # Needs: at
  Scenario: An Enabled Account That Holds the Client Role Is Admitted
    Given the admission "role"
    When an enabled account with the roles "sgc-gateway-client, SGC_GATEWAY_PRODUCER" logs in
    Then the account is admitted

  @id:scn~domain-client-admission_refuses-an-account-without-the-role~1
  # Covers: dom~client-admission~1
  # Needs: at
  Scenario: An Account Without the Client Role Is Refused
    Given the admission "role"
    When an enabled account with the roles "SGC_GATEWAY_PRODUCER" logs in
    Then the account is refused

  @id:scn~domain-client-admission_refuses-a-disabled-account~1
  # Covers: dom~client-admission~1
  # Needs: at
  Scenario: A Disabled Account Is Refused Even With the Client Role
    Given the admission "role"
    When a disabled account with the roles "sgc-gateway-client" logs in
    Then the account is refused

  @id:scn~domain-client-admission_admits-everyone-without-admission~1
  # Covers: dom~client-admission~1
  # Needs: at
  Scenario: Without Admission Every Account Is Admitted
    Given the admission "none"
    When a disabled account with the roles "" logs in
    Then the account is admitted

  @id:scn~domain-client-admission_refuses-an-unknown-setting~1
  # Covers: dom~client-admission~1
  # Needs: at
  Scenario: An Unknown Admission Setting Is Refused With Its Error Code
    When the admission is configured as "roles"
    Then the setting is refused with the error code "E-SGC-79"
