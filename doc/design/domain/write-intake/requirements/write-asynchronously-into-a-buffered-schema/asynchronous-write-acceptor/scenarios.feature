Feature: asynchronous-write-acceptor
  A client that writes asynchronously into a schema it may write is answered as soon as its transaction is durable in the gateway's write
  log, and PostgreSQL applies it later; what cannot be taken asynchronously is refused at once.

  Background:
    Given the DBA created role "teller" with a password and its grants on schemas "accounts" and "transfers"
    And the gateway's apply login may write the schema "transfers" of reference "rewind-bank"
    And the DBA gave the gateway the catalog login of reference "rewind-bank"

  @id:scn~write-intake.asynchronous-write-acceptor-answers-once-the-batch-is-committed~1
  # Covers: req~write-asynchronously-into-a-buffered-schema~1
  # Covers: uc~write-intake.asynchronous-write-acceptor~1
  Scenario: Answer an asynchronous deposit once its batch is committed in the log, before PostgreSQL applies it
    When the teller writes "/* sgc: async */ INSERT INTO transfers.transfer (id, amount) VALUES (7, 10)" through the gateway
    Then the gateway answers "INSERT 0 0" with a notice of warning code "W-SGC-96" and a transaction ID
    And PostgreSQL received no statement of it from the teller's session
    And the row 7 of "transfers.transfer" exists once the gateway applied the log

  @id:scn~write-intake.asynchronous-write-acceptor-registers-the-schema-at-its-first-asynchronous-write~1
  # Covers: req~write-asynchronously-into-a-buffered-schema~1
  # Covers: uc~write-intake.asynchronous-write-acceptor~1
  Scenario: Register a schema nobody declared at its first asynchronous write
    Given no statement declared the schema "transfers"
    When the teller writes "/* sgc: async */ INSERT INTO transfers.transfer (id, amount) VALUES (11, 10)" through the gateway
    Then the gateway answers "INSERT 0 0" with a notice of warning code "W-SGC-96" and a transaction ID
    And "SHOW GATEWAY SCHEMAS" lists "transfers" as buffered on reference "rewind-bank"

  @id:scn~write-intake.asynchronous-write-acceptor-refuses-a-schema-it-cannot-buffer~1
  # Covers: req~write-asynchronously-into-a-buffered-schema~1
  # Covers: uc~write-intake.asynchronous-write-acceptor~1
  Scenario Outline: Refuse a schema that does not exist and one the apply login may not write with the same refusal
    When the teller writes "/* sgc: async */ INSERT INTO <schema>.transfer (id, amount) VALUES (12, 10)" through the gateway
    Then the gateway refuses it with SQLSTATE "42501" and error code "E-SGC-98"
    And "SHOW GATEWAY SCHEMAS" does not list "<schema>"

    Examples:
      | schema   | why                                   |
      | archive  | the DBA created no such schema        |
      | accounts | the apply login may not write it      |

  @id:scn~write-intake.asynchronous-write-acceptor-applies-a-resend-once~1
  # Covers: req~write-asynchronously-into-a-buffered-schema~1
  # Covers: uc~write-intake.asynchronous-write-acceptor~1
  Scenario: Answer a resend with the first answer and apply it once
    When the teller writes "/* sgc: async key='pay-4711' */ INSERT INTO transfers.transfer (id, amount) VALUES (8, 10)" through the gateway twice
    Then both answers carry the same transaction ID
    And the row 8 of "transfers.transfer" exists once the gateway applied the log, and only once

  @id:scn~write-intake.asynchronous-write-acceptor-refuses-another-transaction-under-a-used-key~1
  # Covers: req~write-asynchronously-into-a-buffered-schema~1
  # Covers: uc~write-intake.asynchronous-write-acceptor~1
  Scenario: Refuse another transaction under an idempotency key the log already holds
    When the teller writes "/* sgc: async key='pay-4721' */ INSERT INTO transfers.transfer (id, amount) VALUES (4721, 10)" and then "/* sgc: async key='pay-4721' */ INSERT INTO transfers.transfer (id, amount) VALUES (4722, 10)" through the gateway
    Then the gateway refuses the second with SQLSTATE "22023" and error code "E-SGC-131"
    And the refusal names the key "pay-4721" and no transaction ID
    And the row 4721 of "transfers.transfer" exists once the gateway applied the log, and only once
    And the row 4722 of "transfers.transfer" does not exist once the gateway applied the log

  @id:scn~write-intake.asynchronous-write-acceptor-answers-a-resend-of-a-dead-letter-once~1
  # Covers: req~write-asynchronously-into-a-buffered-schema~1
  # Covers: uc~write-intake.asynchronous-write-acceptor~1
  Scenario: Answer a resend of a transaction that became a dead letter with the first answer, and apply nothing again
    Given the teller writes "/* sgc: sync */ INSERT INTO transfers.transfer (id, amount) VALUES (4723, 10)" through the gateway
    And the teller writes "/* sgc: async key='pay-4723' */ INSERT INTO transfers.transfer (id, amount) VALUES (4723, 10)" through the gateway
    And the transaction of the key "pay-4723" became a dead letter with SQLSTATE "23505"
    When the teller writes "/* sgc: async key='pay-4723' */ INSERT INTO transfers.transfer (id, amount) VALUES (4723, 10)" through the gateway
    Then the gateway answers "INSERT 0 0" with a notice of warning code "W-SGC-96" and a transaction ID
    And both answers carry the same transaction ID
    And the key "pay-4723" has one dead letter

  @id:scn~write-intake.asynchronous-write-acceptor-takes-a-transaction-after-a-committed-synchronous-one~1
  # Covers: req~write-asynchronously-into-a-buffered-schema~1
  # Covers: uc~write-intake.asynchronous-write-acceptor~1
  # Needs: at
  Scenario Outline: Take an asynchronous transaction after the session committed a synchronous one
    When the teller commits a synchronous transaction "<first>" and then writes in one transaction "/* sgc: async key='<key>' */ INSERT INTO transfers.transfer (id, amount) VALUES (<id>, 10)"
    Then the commit of the second transaction answers with a notice of warning code "W-SGC-96" and a transaction ID
    And the row <id> of "transfers.transfer" exists once the gateway applied the log

    Examples:
      | first                                    | key      | id   |
      | SELECT 1                                 | pay-4741 | 4741 |
      | SELECT count(*) FROM transfers.transfer  | pay-4742 | 4742 |

  @id:scn~write-intake.asynchronous-write-acceptor-takes-the-key-of-set-local~1
  # Covers: req~write-asynchronously-into-a-buffered-schema~1
  # Covers: uc~write-intake.asynchronous-write-acceptor~1
  Scenario: Take the idempotency key and the write mode from the session when the driver strips comments
    When the teller writes in one transaction "SET LOCAL sgc.write_mode = 'async'", "SET LOCAL sgc.idempotency_key = 'pay-4712'", and "INSERT INTO transfers.transfer (id, amount) VALUES (9, 10)" twice
    Then both answers carry the same transaction ID

  @id:scn~write-intake.asynchronous-write-acceptor-keeps-the-sessions-search-path~1
  # Covers: req~write-asynchronously-into-a-buffered-schema~1
  # Covers: uc~write-intake.asynchronous-write-acceptor~1
  Scenario: Apply an unqualified table name to the table the session's search path named
    When the teller writes "SET search_path = transfers" and then "/* sgc: async */ INSERT INTO transfer (id, amount) VALUES (10, 10)" through the gateway
    Then the row 10 of "transfers.transfer" exists once the gateway applied the log

  @id:scn~write-intake.asynchronous-write-acceptor-answers-a-synchronous-write-as-postgresql~1
  # Covers: req~write-asynchronously-into-a-buffered-schema~1
  # Covers: uc~write-intake.asynchronous-write-acceptor~1
  Scenario: Answer a synchronous write on the same schema with PostgreSQL's own answer
    When the teller writes "/* sgc: sync */ INSERT INTO transfers.transfer (id, amount) VALUES (17, 10)" through the gateway
    Then the gateway answers "INSERT 0 1"

  @id:scn~write-intake.asynchronous-write-acceptor-refuses-what-it-cannot-take-asynchronously~1
  # Covers: req~write-asynchronously-into-a-buffered-schema~1
  # Covers: uc~write-intake.asynchronous-write-acceptor~1
  Scenario Outline: Refuse at once what cannot be taken asynchronously, and buffer nothing
    When the teller writes "<statement>" through the gateway
    Then the gateway refuses it with SQLSTATE "<sqlstate>" and error code "<code>"
    And nothing was buffered

    Examples:
      | statement                                                                                       | sqlstate | code     |
      | /* sgc: async */ INSERT INTO transfers.transfer (id, amount) VALUES (12, 'eleven')              | 22P02    | E-SGC-92 |
      | /* sgc: async */ INSERT INTO transfers.transfr (id, amount) VALUES (12, 10)                     | 42P01    | E-SGC-85 |
      | /* sgc: async */ TRUNCATE transfers.transfer                                                    | 0A000    | E-SGC-93 |
      | /* sgc: async */ INSERT INTO transfers.transfer (id, amount) SELECT id + 100, amount FROM transfers.transfer | 0A000 | E-SGC-93 |

  @id:scn~write-intake.asynchronous-write-acceptor-checks-a-bound-parameter-like-a-literal~1
  # Covers: req~write-asynchronously-into-a-buffered-schema~1
  # Covers: uc~write-intake.asynchronous-write-acceptor~1
  Scenario: Refuse a bound parameter value its column cannot read in any session
    When the teller prepares "/* sgc: async */ INSERT INTO transfers.transfer (id, amount) VALUES ($1, $2)" and executes it with "13" and "eleven"
    Then the gateway refuses it with SQLSTATE "22P02" and error code "E-SGC-92"
    And nothing was buffered

  @id:scn~write-intake.asynchronous-write-acceptor-refuses-a-mixed-transaction~1
  # Covers: req~write-asynchronously-into-a-buffered-schema~1
  # Covers: uc~write-intake.asynchronous-write-acceptor~1
  Scenario: Refuse a write whose mode differs from the first write of its transaction
    When the teller writes in one transaction "/* sgc: async */ INSERT INTO transfers.transfer (id, amount) VALUES (14, 10)" and "/* sgc: sync */ INSERT INTO transfers.transfer (id, amount) VALUES (15, 10)"
    Then the gateway refuses the second with SQLSTATE "25000" and error code "E-SGC-94"

  @id:scn~write-intake.asynchronous-write-acceptor-refuses-past-the-backlog-limit~1
  # Covers: req~write-asynchronously-into-a-buffered-schema~1
  # Covers: uc~write-intake.asynchronous-write-acceptor~1
  Scenario: Refuse a new asynchronous write with a retryable error while the backlog is full
    Given the backlog of "transfers" holds "sgc.gateway.buffer.max-backlog" unapplied transactions
    When the teller writes "/* sgc: async */ INSERT INTO transfers.transfer (id, amount) VALUES (16, 10)" through the gateway
    Then the gateway refuses it with SQLSTATE "53400" and error code "E-SGC-95"

  @id:scn~write-intake.asynchronous-write-acceptor-refuses-on-a-prefix-another-installation-claimed~1
  # Covers: req~write-asynchronously-into-a-buffered-schema~1
  # Covers: uc~write-intake.asynchronous-write-acceptor~1
  Scenario: Refuse asynchronous writes, and write nothing, while another installation owns the write log's prefix
    Given another installation of the gateway claimed the write log's prefix in object storage
    When the teller writes "/* sgc: async */ INSERT INTO transfers.transfer (id, amount) VALUES (17, 10)" through the gateway
    Then the gateway refuses it with SQLSTATE "58000" and error code "E-SGC-105"
    And the refusal names error code "E-SGC-116"
    And nothing was buffered

  @id:scn~write-intake.asynchronous-write-acceptor-lets-the-session-read-its-asynchronous-write~1
  # Covers: req~write-asynchronously-into-a-buffered-schema~1
  # Covers: uc~write-intake.asynchronous-write-acceptor~1
  Scenario: Read an asynchronous deposit back at once in the same session
    When the teller writes "/* sgc: async */ INSERT INTO transfers.transfer (id, amount) VALUES (18, 10)" and then "SELECT count(*) FROM transfers.transfer WHERE id = 18" through the gateway
    Then the read answers 1 without a notice of warning code "W-SGC-120"

  @id:scn~write-intake.asynchronous-write-acceptor-runs-a-synchronous-write-after-the-sessions-asynchronous-ones~1
  # Covers: req~write-asynchronously-into-a-buffered-schema~1
  # Covers: uc~write-intake.asynchronous-write-acceptor~1
  Scenario: Run a synchronous update after the session's asynchronous deposit was applied
    When the teller writes "/* sgc: async */ INSERT INTO transfers.transfer (id, amount) VALUES (19, 10)" and then "/* sgc: sync */ UPDATE transfers.transfer SET amount = 20 WHERE id = 19" through the gateway
    Then the gateway answers "UPDATE 1"

  @id:scn~write-intake.asynchronous-write-acceptor-warns-a-read-that-waited-too-long~1
  # Covers: req~write-asynchronously-into-a-buffered-schema~1
  # Covers: uc~write-intake.asynchronous-write-acceptor~1
  Scenario: Answer a read with a warning when the session's asynchronous deposit is not applied in time
    Given the gateway's apply of buffered schemas is held
    When the teller writes "/* sgc: async */ INSERT INTO transfers.transfer (id, amount) VALUES (20, 10)" and then "SELECT count(*) FROM transfers.transfer WHERE id = 20" through the gateway
    Then the read answers 0 with a notice of warning code "W-SGC-120"
    And the metric "sgc.gateway.buffer.read-your-writes.wait" counted the wait

  @id:scn~write-intake.asynchronous-write-acceptor-refuses-a-synchronous-write-that-waited-too-long~1
  # Covers: req~write-asynchronously-into-a-buffered-schema~1
  # Covers: uc~write-intake.asynchronous-write-acceptor~1
  Scenario: Refuse a synchronous write when the session's asynchronous deposit is not applied in time
    Given the gateway's apply of buffered schemas is held
    When the teller writes "/* sgc: async */ INSERT INTO transfers.transfer (id, amount) VALUES (21, 10)" and then "/* sgc: sync */ UPDATE transfers.transfer SET amount = 20 WHERE id = 21" through the gateway
    Then the gateway refuses it with SQLSTATE "55000" and error code "E-SGC-121"

  @id:scn~write-intake.asynchronous-write-acceptor-reads-another-schema-without-waiting~1
  # Covers: req~write-asynchronously-into-a-buffered-schema~1
  # Covers: uc~write-intake.asynchronous-write-acceptor~1
  Scenario: Read another schema at once while the session's asynchronous deposit waits for its apply
    Given the gateway's apply of buffered schemas is held
    When the teller writes "/* sgc: async */ INSERT INTO transfers.transfer (id, amount) VALUES (22, 10)" and then "SELECT count(*) FROM accounts.account" through the gateway
    Then the read is answered at once without a notice of warning code "W-SGC-120"

  @id:scn~write-intake.asynchronous-write-acceptor-refuses-a-write-the-clients-role-may-not-make~1
  # Covers: req~write-asynchronously-into-a-buffered-schema~1
  # Covers: uc~write-intake.asynchronous-write-acceptor~1
  Scenario: Refuse an asynchronous write the teller's role may not make, and buffer nothing
    Given the DBA revoked the teller's INSERT on "transfers.transfer"
    And the gateway refreshed its grant snapshot
    When the teller writes "/* sgc: async */ INSERT INTO transfers.transfer (id, amount) VALUES (23, 10)" through the gateway
    Then the gateway refuses it with SQLSTATE "42501" and error code "E-SGC-122"
    And nothing was buffered

  @id:scn~write-intake.asynchronous-write-acceptor-accepts-a-write-the-clients-role-may-make-through-a-role~1
  # Covers: req~write-asynchronously-into-a-buffered-schema~1
  # Covers: uc~write-intake.asynchronous-write-acceptor~1
  Scenario: Accept an asynchronous write the teller may make only through a role it is a member of
    Given the DBA revoked the teller's INSERT on "transfers.transfer"
    And the DBA granted INSERT on "transfers.transfer" to the role "transfer_writers" of the teller
    And the gateway refreshed its grant snapshot
    When the teller writes "/* sgc: async */ INSERT INTO transfers.transfer (id, amount) VALUES (24, 10)" through the gateway
    Then the gateway answers "INSERT 0 0" with a notice of warning code "W-SGC-96" and a transaction ID
    And the row 24 of "transfers.transfer" exists once the gateway applied the log

  @id:scn~write-intake.asynchronous-write-acceptor-refuses-a-table-with-row-level-security~1
  # Covers: req~write-asynchronously-into-a-buffered-schema~1
  # Covers: uc~write-intake.asynchronous-write-acceptor~1
  Scenario: Refuse an asynchronous write into a table with row-level security, and buffer nothing
    Given the DBA enabled row-level security on "transfers.transfer"
    And the gateway refreshed its grant snapshot
    When the teller writes "/* sgc: async */ INSERT INTO transfers.transfer (id, amount) VALUES (25, 10)" through the gateway
    Then the gateway refuses it with SQLSTATE "0A000" and error code "E-SGC-123"
    And nothing was buffered

  @id:scn~write-intake.asynchronous-write-acceptor-refuses-a-write-after-the-session-changed-its-role~1
  # Covers: req~write-asynchronously-into-a-buffered-schema~1
  # Covers: uc~write-intake.asynchronous-write-acceptor~1
  Scenario: Refuse an asynchronous write after the session changed its role
    Given the DBA granted INSERT on "transfers.transfer" to the role "transfer_writers" of the teller
    When the teller writes "SET ROLE transfer_writers" and then "/* sgc: async */ INSERT INTO transfers.transfer (id, amount) VALUES (26, 10)" through the gateway
    Then the gateway refuses the second with SQLSTATE "0A000" and error code "E-SGC-124"

  @pending
  @Slow
  @id:scn~write-intake.asynchronous-write-acceptor-refuses-a-write-while-the-grants-are-not-known~1
  # Covers: req~write-asynchronously-into-a-buffered-schema~1
  # Covers: uc~write-intake.asynchronous-write-acceptor~1
  Scenario: Refuse an asynchronous write with a retryable error while the gateway's grant snapshot is too old
    Given the gateway's refresh of its grant snapshot is held longer than the snapshot's maximum age
    When the teller writes "/* sgc: async */ INSERT INTO transfers.transfer (id, amount) VALUES (27, 10)" through the gateway
    Then the gateway refuses it with SQLSTATE "57P03" and error code "E-SGC-125"
    And nothing was buffered
