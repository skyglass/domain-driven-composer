@pending @domain
Feature: Account
  An account of one customer with a balance that changes only through its events.

  @id:scn~rewind-bank.account-opens-with-a-zero-balance~1
  # Covers: dom~rewind-bank.account~1
  Scenario: Account Opens with a Zero Balance
    When account "acc-42" is opened for "anna"
    Then its balance is 0 and its version 1

  @id:scn~rewind-bank.account-refuses-a-non-positive-amount~1
  # Covers: dom~rewind-bank.account~1
  Scenario: Account Refuses a Non Positive Amount
    When 0 is deposited to "acc-42"
    Then the deposit is refused with error code "E-DEMO-2"

  @id:scn~rewind-bank.account-never-goes-below-zero~1
  # Covers: dom~rewind-bank.account~1
  Scenario: Account Never Goes Below Zero
    Given "acc-42" has 30
    When 31 is withdrawn
    Then the withdrawal is refused with error code "E-DEMO-1"

  @id:scn~rewind-bank.account-goes-below-zero-only-with-an-approved-overdraft~1
  # Covers: dom~rewind-bank.account~1
  Scenario: Account Goes Below Zero Only with an Approved Overdraft
    Given "acc-42" has 30 and an approved overdraft of 500
    When 400 is withdrawn
    Then the balance is -370

  @id:scn~rewind-bank.account-refuses-a-withdrawal-with-a-blocked-card~1
  # Covers: dom~rewind-bank.account~1
  Scenario: Account Refuses a Withdrawal with a Blocked Card
    Given card "card-2" of "acc-42" is blocked
    When 10 is withdrawn with "card-2"
    Then the withdrawal is refused with error code "E-DEMO-4"

  @id:scn~rewind-bank.account-credits-interest-on-its-current-balance~1
  # Covers: dom~rewind-bank.account~1
  Scenario: Account Credits Interest on its Current Balance
    Given "acc-42" has 50
    When 10% interest is credited
    Then "InterestCredited" holds 5
