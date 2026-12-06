@pending
Feature: serve-many-customers-in-parallel
  The bank must serve many customers in parallel from a configured number of stateless `bank-app` nodes and several gateway instances, with consumer groups split across the nodes, writes in parallel without table locks, no lost update, and the totals preserved.

  @component
  @id:scn~rewind-bank.runs-the-bank-on-a-configured-number-of-nodes~1
  # Covers: req~rewind-bank.serve-many-customers-in-parallel~1
  Scenario: Runs the Bank on a Configured Number of Nodes
    Given the developer sets "replicas: 3" for "bank-app" and 12 segments for consumer group "statements"
    When the bank starts
    Then each node claims 4 segments of "statements", and transfers are accepted on every node

  @integration
  @id:scn~rewind-bank.handles-each-event-once-per-consumer-group~1
  # Covers: req~rewind-bank.serve-many-customers-in-parallel~1
  Scenario: Handles Each Event Once Per Consumer Group
    Given consumer groups "statements", "notifications", and "summaries" run on 3 nodes
    When 1,000 deposits are stored
    Then each group handles each deposit once, and "anna" gets one notification per deposit

  @component
  @id:scn~rewind-bank.rebalances-when-a-node-stops~1
  # Covers: req~rewind-bank.serve-many-customers-in-parallel~1
  Scenario: Rebalances When a Node Stops
    Given 3 nodes share the segments of every group
    When one node is killed during 10,000 transfers
    Then its segments move to the others, every transfer completes once, and the total of all balances is unchanged

  @integration
  @id:scn~rewind-bank.transfers-in-parallel-without-table-locks~1
  # Covers: req~rewind-bank.serve-many-customers-in-parallel~1
  Scenario: Transfers in Parallel Without Table Locks
    Given 50 sessions transfer between different pairs of accounts at the same moment
    Then no session waits for another, no lock on a whole table is taken, and conflicts arise only on the same account

  @integration
  @id:scn~rewind-bank.routes-the-commands-of-an-account-to-one-node~1
  # Covers: req~rewind-bank.serve-many-customers-in-parallel~1
  Scenario: Routes the Commands of an Account to One Node
    Given 3 nodes and commands for "acc-42" arriving at every node
    Then they are handled on the node that owns the segment of "acc-42", one after the other, with no stale expected version

  @integration
  @id:scn~rewind-bank.keeps-the-total-of-parallel-transfers~1
  # Covers: req~rewind-bank.serve-many-customers-in-parallel~1
  Scenario: Keeps the Total of Parallel Transfers
    Given 100 accounts with 1000 each
    When two instances of "bank-app" run 10,000 random transfers in parallel
    Then the total of all balances is still 100,000 and every account's state equals the replay of its events

  @integration
  @id:scn~rewind-bank.shares-the-account-summary-across-instances~1
  # Covers: req~rewind-bank.serve-many-customers-in-parallel~1
  Scenario: Shares the Account Summary Across Instances
    Given two instances run processor "account-summary"
    When 1,000 events arrive
    Then each event is handled once, in order within its account, by the instance that claimed its segment
