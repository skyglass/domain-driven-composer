@pending
Feature: run-every-account-as-an-actor
  Every account and every transfer must run as an actor on the node that owns it, so the commands of one account never conflict, idle accounts cost no memory, and a lost node loses no command.

  @integration
  @id:scn~rewind-bank.handles-the-deposits-of-an-account-one-at-a-time~1
  # Covers: req~rewind-bank.run-every-account-as-an-actor~1
  Scenario: Handles the Deposits of an Account One at a Time
    Given 100 deposits to "acc-42" arrive at the same moment on three nodes
    Then the actor of "acc-42" handles them one after the other, and none is retried for a stale expected version

  @integration
  @id:scn~rewind-bank.passivates-an-idle-account-and-recovers-it~1
  # Covers: req~rewind-bank.run-every-account-as-an-actor~1
  Scenario: Passivates an Idle Account and Recovers it
    Given the actor of "acc-42" is passivated after 10 minutes idle
    When "anna" deposits again
    Then the actor is recovered from its latest snapshot and later events, and the deposit is stored

  @component
  @id:scn~rewind-bank.moves-account-actors-when-a-node-dies~1
  # Covers: req~rewind-bank.run-every-account-as-an-actor~1
  Scenario: Moves Account Actors When a Node Dies
    Given 3 nodes host the account actors during 10,000 transfers
    When one node is killed
    Then its actors are recovered on the other nodes, every transfer completes once, and the total of all balances is unchanged

  @integration
  @id:scn~rewind-bank.exchanges-transfer-messages-once~1
  # Covers: req~rewind-bank.run-every-account-as-an-actor~1
  Scenario: Exchanges Transfer Messages Once
    Given the actor of transfer "t-1" sends "Withdraw" to "acc-42" and "Deposit" to "acc-7"
    When the node of "acc-7" crashes after receiving "Deposit" but before answering
    Then "Deposit" is delivered again and applied once, and "t-1" completes

  @integration
  @id:scn~rewind-bank.refuses-a-deposit-when-the-mailbox-is-full~1
  # Covers: req~rewind-bank.run-every-account-as-an-actor~1
  Scenario: Refuses a Deposit When the Mailbox Is Full
    Given the mailbox of "acc-42" is full
    When "payments-feed" sends another deposit
    Then it is refused at once with warning code "W-CLI-1" and the mitigation to retry later

  @integration
  @id:scn~rewind-bank.restarts-a-failing-account-and-parks-the-command~1
  # Covers: req~rewind-bank.run-every-account-as-an-actor~1
  Scenario: Restarts a Failing Account and Parks the Command
    Given the interest handler of "acc-42" fails three times
    Then the actor is restarted from its events after each failure, and the command is parked as a dead letter
