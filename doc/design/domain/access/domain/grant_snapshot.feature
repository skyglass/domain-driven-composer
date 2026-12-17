@domain
Feature: Grant Snapshot
  Decides a role's asynchronous write from the grants PostgreSQL's catalog showed at the last refresh.

  Background:
    Given a grant snapshot of "transfers.transfer" with the columns "id, amount", refreshed 1 second ago

  @id:scn~domain-grant-snapshot_allows-a-write-the-role-may-make~1
  # Covers: dom~grant-snapshot~1
  # Needs: at
  Scenario Outline: A Write the Role May Make Is Allowed
    Given the role "teller" holds "INSERT, SELECT, UPDATE, DELETE" on "transfers.transfer"
    When "teller" writes "<write>"
    Then the write is allowed

    Examples:
      | write                                             |
      | INSERT (id, amount)                               |
      | UPDATE (amount) READING (id)                      |
      | DELETE READING (id)                               |

  @id:scn~domain-grant-snapshot_refuses-a-missing-privilege~1
  # Covers: dom~grant-snapshot~1
  # Needs: at
  Scenario Outline: A Write That Lacks a Privilege Is Refused, Naming It
    Given the role "teller" holds "<holds>" on "transfers.transfer"
    When "teller" writes "<write>"
    Then the write is refused with SQLSTATE "42501" and "E-SGC-122" naming "<missing>"

    Examples:
      | holds                    | write                        | missing           |
      | SELECT                   | INSERT (id, amount)          | INSERT on transfers.transfer (id)     |
      | INSERT(id), SELECT       | INSERT (id, amount)          | INSERT on transfers.transfer (amount) |
      | INSERT(id)               | INSERT                       | INSERT on transfers.transfer (amount) |
      | UPDATE(amount)           | UPDATE (amount) READING (id) | SELECT on transfers.transfer (id)     |
      | SELECT                   | DELETE READING (id)          | DELETE on transfers.transfer          |
      | NO USAGE                 | DELETE                       | USAGE on schema transfers             |

  @id:scn~domain-grant-snapshot_needs-the-sequence-of-a-default~1
  # Covers: dom~grant-snapshot~1
  # Needs: at
  Scenario: An Insert That Leaves a Column to Its Sequence Needs the Sequence
    Given the column "id" of "transfers.transfer" takes its default from the sequence "transfers.transfer_id_seq"
    And the role "teller" holds "INSERT" on "transfers.transfer"
    When "teller" writes "INSERT (amount)"
    Then the write is refused with SQLSTATE "42501" and "E-SGC-122" naming "USAGE on sequence transfers.transfer_id_seq"

  @id:scn~domain-grant-snapshot_refuses-row-level-security~1
  # Covers: dom~grant-snapshot~1
  # Needs: at
  Scenario Outline: A Table With Row-Level Security Refuses the Write Unless the Role Bypasses It
    Given "transfers.transfer" has row-level security
    And the role "teller" holds "<holds>" on "transfers.transfer"
    When "teller" writes "INSERT (id, amount)"
    Then the write is <answer>

    Examples:
      | holds                       | answer                                              |
      | INSERT                      | refused with SQLSTATE "0A000" and "E-SGC-123"      |
      | INSERT, BYPASS ROW SECURITY | allowed                                             |

  @id:scn~domain-grant-snapshot_refuses-a-changed-role~1
  # Covers: dom~grant-snapshot~1
  # Needs: at
  Scenario: A Session That Changed Its Role Is Refused
    Given the role "teller" holds "INSERT" on "transfers.transfer"
    When "teller" writes "INSERT (id, amount)" after changing its role
    Then the write is refused with SQLSTATE "0A000" and "E-SGC-124"

  @id:scn~domain-grant-snapshot_refuses-what-it-cannot-decide~1
  # Covers: dom~grant-snapshot~1
  # Needs: at
  Scenario Outline: A Write the Snapshot Cannot Decide Is Refused
    Given the role "teller" holds "INSERT, SELECT, UPDATE, DELETE" on "transfers.transfer"
    When "teller" writes "<write>"
    Then the write is refused with SQLSTATE "0A000" and "E-SGC-126"

    Examples:
      | write                                 |
      | MERGE                                 |
      | INSERT (id, amount) FROM other.rates  |
      | INSERT (id, amount) CALLING nextval   |

  @id:scn~domain-grant-snapshot_covers-only-the-tables-and-columns-it-knows~1
  # Covers: dom~grant-snapshot~1
  # Needs: at
  Scenario Outline: A Snapshot Covers Only a Write on the Tables and Columns It Knows
    When a write names "<write>"
    Then the snapshot <answer> it

    Examples:
      | write                            | answer        |
      | INSERT (id, amount)              | covers        |
      | UPDATE (amount) READING (id)     | covers        |
      | INSERT (id, note)                | does not cover |
      | UPDATE (amount) READING (note)   | does not cover |

  @id:scn~domain-grant-snapshot_refuses-an-old-snapshot~1
  # Covers: dom~grant-snapshot~1
  # Needs: at
  Scenario: A Snapshot Older Than Its Maximum Age Refuses Every Write With a Retryable Error
    Given the role "teller" holds "INSERT" on "transfers.transfer"
    And the snapshot's maximum age is 60 seconds
    When "teller" writes "INSERT (id, amount)" 61 seconds after the refresh
    Then the write is refused with SQLSTATE "57P03" and "E-SGC-125"
