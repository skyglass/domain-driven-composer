@pending
Feature: buffered-batch-applier
  The leader applies a buffered schema's asynchronous transactions in the order of its write log, many in one
  PostgreSQL transaction, each once; a transaction that fails is kept as a dead letter and blocks nothing.

  Background:
    Given the DBA created role "teller" with a password and its grants on schemas "accounts" and "transfers"
    And the gateway's apply login may write the schema "transfers" of reference "rewind-bank"
    And the schema owner declared "CREATE BUFFERED SCHEMA transfers AT \"rewind-bank\" WITH DEFAULT_WRITE_MODE = 'ASYNCHRONOUS'"

  @id:scn~log-apply.buffered-batch-applier-applies-many-transactions-in-one-commit~1
  # Covers: req~apply-buffered-writes-in-batches~1
  # Covers: uc~log-apply.buffered-batch-applier~1
  Scenario: Apply 200 asynchronous deposits with fewer PostgreSQL commits than transactions, in log order
    When the teller sends 200 asynchronous deposits through the gateway
    Then every deposit is in "transfers.transfer" once the gateway applied the log
    And "rewind-bank" committed fewer than 200 transactions for them
    And the deposits were applied in the order of the log

  @id:scn~log-apply.buffered-batch-applier-dead-letters-a-failing-transaction~1
  # Covers: req~apply-buffered-writes-in-batches~1
  # Covers: uc~log-apply.buffered-batch-applier~1
  Scenario: Keep a deposit PostgreSQL refuses at apply as a dead letter, and apply the rest of its batch
    Given the DBA inserted the row 20 into "transfers.transfer" directly
    When the teller sends asynchronous deposits 19, 20, and 21 through the gateway
    Then the deposits 19 and 21 are in "transfers.transfer" once the gateway applied the log
    And the deposit 20 is a dead letter with SQLSTATE "23505"
    And the teller's next statement in the session gets a notice of warning code "W-DDC-97" naming it

  @id:scn~log-apply.buffered-batch-applier-applies-with-its-own-login~1
  # Covers: req~apply-buffered-writes-in-batches~1
  # Covers: uc~log-apply.buffered-batch-applier~1
  Scenario: Apply with the gateway's apply login, which acts for no one
    When the teller sends an asynchronous deposit through the gateway
    Then "rewind-bank" saw it written by the apply login, without SET ROLE

  @id:scn~log-apply.buffered-batch-applier-loses-nothing-in-a-crash~1
  # Covers: req~apply-buffered-writes-in-batches~1
  # Covers: uc~log-apply.buffered-batch-applier~1
  Scenario: Apply a deposit answered before a crash once after the restart
    Given the applier stops before it applies
    When the teller sends an asynchronous deposit through the gateway and the gateway restarts
    Then the deposit is in "transfers.transfer" once, after the gateway applied the log

  @id:scn~log-apply.buffered-batch-applier-takes-two-instances-writes-once~1
  # Covers: req~apply-buffered-writes-in-batches~1
  # Covers: uc~log-apply.buffered-batch-applier~1
  Scenario: Two instances write the same schema's log at once, and every transaction is applied once
    When two instances take 100 asynchronous deposits each at the same time
    Then all 200 deposits are in "transfers.transfer" once the gateway applied the log, each once
