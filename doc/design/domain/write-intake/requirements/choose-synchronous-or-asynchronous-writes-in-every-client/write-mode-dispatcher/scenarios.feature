Feature: write-mode-dispatcher
  A developer chooses per transaction whether a write is answered by the database or once it is durable in the
  gateway's write log, from a Java, a Python, and a Go client with its usual driver.

  Background:
    Given the DBA created role "teller" with a password and its grants on schemas "accounts" and "transfers"
    And the gateway's apply login may write the schema "transfers" of reference "rewind-bank"
    And the DBA gave the gateway the catalog login of reference "rewind-bank"

  @Slow
  @id:scn~write-intake.write-mode-dispatcher-answers-a-synchronous-write-with-the-databases-answer~1
  # Covers: req~choose-synchronous-or-asynchronous-writes-in-every-client~1
  # Covers: uc~write-intake.write-mode-dispatcher~1
  # Needs: at
  Scenario Outline: Answer a synchronous write of every client with the database's own answer
    When the teller's <client> client writes "/* sgc: sync */ INSERT INTO transfers.transfer (id, amount) VALUES (<id>, 10)" through the gateway
    Then the client is answered with 1 row
    And the row <id> of "transfers.transfer" exists at once

    Examples:
      | client                     | id   |
      | Java with the JDBC driver  | 8101 |
      | Python with psycopg        | 8102 |
      | Go with pgx                | 8103 |

  @Slow
  @id:scn~write-intake.write-mode-dispatcher-answers-an-asynchronous-write-once-it-is-durable~1
  # Covers: req~choose-synchronous-or-asynchronous-writes-in-every-client~1
  # Covers: uc~write-intake.write-mode-dispatcher~1
  # Needs: at
  Scenario Outline: Answer an asynchronous write of every client once it is durable, and apply it later
    When the teller's <client> client writes "/* sgc: async key='<key>' */ INSERT INTO transfers.transfer (id, amount) VALUES (<id>, 10)" through the gateway
    Then the client is answered with 0 rows and a notice of warning code "W-SGC-96" with a transaction ID
    And "SHOW GATEWAY OUTCOME '<key>'" shows the state "applied" once the gateway applied the log

    Examples:
      | client                     | id   | key       |
      | Java with the JDBC driver  | 8111 | three-111 |
      | Python with psycopg        | 8112 | three-112 |
      | Go with pgx                | 8113 | three-113 |

  @Slow
  @id:scn~write-intake.write-mode-dispatcher-reads-an-asynchronous-write-after-its-commit~1
  # Covers: req~choose-synchronous-or-asynchronous-writes-in-every-client~1
  # Covers: uc~write-intake.write-mode-dispatcher~1
  # Needs: at
  Scenario Outline: Read an asynchronous write in the same session after its commit
    When the teller's <client> client commits "/* sgc: async */ INSERT INTO transfers.transfer (id, amount) VALUES (<id>, 10)" and then reads the row <id> in the same session
    Then the read finds the row <id>

    Examples:
      | client                     | id   |
      | Java with the JDBC driver  | 8121 |
      | Python with psycopg        | 8122 |
      | Go with pgx                | 8123 |

  @Slow
  @id:scn~write-intake.write-mode-dispatcher-chooses-the-write-mode-by-the-session-setting~1
  # Covers: req~choose-synchronous-or-asynchronous-writes-in-every-client~1
  # Covers: uc~write-intake.write-mode-dispatcher~1
  # Needs: at
  Scenario: Choose the asynchronous mode by the session setting when the driver sends no comment
    When the teller's Java with the JDBC driver client sets "sgc.write_mode" to "async" and writes "INSERT INTO transfers.transfer (id, amount) VALUES (8131, 10)" through the gateway
    Then the client is answered with 0 rows and a notice of warning code "W-SGC-96" with a transaction ID
    And the row 8131 of "transfers.transfer" exists once the gateway applied the log

  @Slow
  @id:scn~write-intake.write-mode-dispatcher-writes-asynchronously-after-a-synchronous-commit-on-a-pooled-connection~1
  # Covers: req~choose-synchronous-or-asynchronous-writes-in-every-client~1
  # Covers: uc~write-intake.write-mode-dispatcher~1
  # Needs: at
  Scenario: Write asynchronously on a pooled sgc-jdbc connection that committed a synchronous transaction
    Given the teller's pooled sgc-jdbc connection committed "/* sgc: sync */ INSERT INTO transfers.transfer (id, amount) VALUES (8141, 10)"
    When the same connection commits "/* sgc: async */ INSERT INTO transfers.transfer (id, amount) VALUES (8142, 10)"
    Then the commit is answered with a warning of code "W-SGC-96" with a transaction ID
    And the row 8142 of "transfers.transfer" exists once the gateway applied the log

  @Slow
  @id:scn~write-intake.write-mode-dispatcher-runs-the-user-guides-example-of-every-client~1
  # Covers: req~choose-synchronous-or-asynchronous-writes-in-every-client~1
  # Covers: uc~write-intake.write-mode-dispatcher~1
  # Needs: at
  Scenario Outline: Run the user guide's example of every client as a reader would
    When the teller runs the user guide's example for <client> with the row <id> and the key "<key>"
    Then the example prints "synchronous: 1 row"
    And the example prints an asynchronous answer of 0 rows with a notice of warning code "W-SGC-96"
    And the example prints "outcome: applied"

    Examples:
      | client                     | id   | key       |
      | Java with the JDBC driver  | 8151 | guide-152 |
      | Python with psycopg        | 8153 | guide-154 |
      | Go with pgx                | 8155 | guide-156 |

  @Slow
  @id:scn~write-intake.write-mode-dispatcher-runs-the-user-guides-producer-example~1
  # Covers: req~choose-synchronous-or-asynchronous-writes-in-every-client~1
  # Covers: uc~write-intake.write-mode-dispatcher~1
  # Needs: at
  Scenario: Run the user guide's Java example of a producer that resends a write after a lost answer
    When the teller runs the user guide's producer example for "guide-feed" from the row 8161
    Then the example's resend is answered with the transaction ID of its first write, and its next write with another
    And the example prints "outcome: applied"
