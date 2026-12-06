@pending
Feature: aggregate-linker
  A reference from one aggregate to another must be stored as a row of an append-only link table of its own, keyed by the hash keys of both aggregates with the role of the reference, so that relationships and their history are joined with SQL without changing either aggregate.

  @id:scn~composition.aggregate-linker-stores-a-reference-as-a-link-row~1
  # Covers: req~link-aggregates-in-link-tables~1
  # Covers: uc~composition.aggregate-linker~1
  Scenario: Store a reference as a link row
    Given aggregate "transfer" references account "from" and account "to"
    When "bank-app" transfers 50 from "acc-42" to "acc-7"
    Then the link table "transfer_account_link" holds the transfer with "acc-42" as "from" and "acc-7" as "to", in the transaction of its events

  @id:scn~composition.aggregate-linker-joins-transfers-and-accounts-through-the-link-table~1
  # Covers: req~link-aggregates-in-link-tables~1
  # Covers: uc~composition.aggregate-linker~1
  Scenario: Join transfers and accounts through the link table
    Given several transfers between accounts "acc-42" and "acc-7"
    When the analyst sums the transfers out of "acc-42" with SQL through the link table
    Then the result is the sum of those transfers
