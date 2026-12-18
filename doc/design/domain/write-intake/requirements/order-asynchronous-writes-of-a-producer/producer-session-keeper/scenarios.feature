@integration
Feature: producer-session-keeper
  A producer names itself, its epoch, and its sequence number in the marker of its asynchronous writes; the gateway
  takes its writes into a schema only in sequence, answers a resend with its first answer, refuses a gap, a repeat
  under another key, a fenced epoch, and a write beyond the in-flight limit, and nothing of a refused write is buffered.

  Background:
    Given the DBA created role "teller" with a password and its grants on schemas "accounts" and "transfers"
    And the gateway's apply login may write the schema "transfers" of reference "rewind-bank"
    And the DBA gave the gateway the catalog login of reference "rewind-bank"

  @id:scn~write-intake.producer-session-keeper-takes-a-producers-writes-in-sequence~1
  # Covers: req~order-asynchronous-writes-of-a-producer~1
  # Covers: uc~write-intake.producer-session-keeper~1
  # Needs: at
  Scenario: Take a producer's writes in its sequence
    When the teller's producer sends "/* sgc: async key='feed-4801' producer='feed-a' epoch='1' seq='1' */ INSERT INTO transfers.transfer (id, amount) VALUES (4801, 10)" and then "/* sgc: async key='feed-4802' producer='feed-a' epoch='1' seq='2' */ INSERT INTO transfers.transfer (id, amount) VALUES (4802, 10)"
    Then the gateway answers "INSERT 0 0" with a notice of warning code "W-SGC-96" and a transaction ID
    And the row 4801 of "transfers.transfer" exists once the gateway applied the log
    And the row 4802 of "transfers.transfer" exists once the gateway applied the log

  @id:scn~write-intake.producer-session-keeper-answers-a-resend-in-sequence~1
  # Covers: req~order-asynchronous-writes-of-a-producer~1
  # Covers: uc~write-intake.producer-session-keeper~1
  # Needs: at
  Scenario: Answer a resend after a lost answer with its first answer, keeping its place in the sequence
    When the teller's producer sends "/* sgc: async key='feed-4803' producer='feed-b' epoch='1' seq='1' */ INSERT INTO transfers.transfer (id, amount) VALUES (4803, 10)" twice
    Then both answers carry the same transaction ID
    And the row 4803 of "transfers.transfer" exists once the gateway applied the log, and only once

  @id:scn~write-intake.producer-session-keeper-refuses-a-repeat-under-another-key~1
  # Covers: req~order-asynchronous-writes-of-a-producer~1
  # Covers: uc~write-intake.producer-session-keeper~1
  # Needs: at
  Scenario: Refuse a sequence number repeated under another idempotency key
    When the teller's producer sends "/* sgc: async key='feed-4804' producer='feed-c' epoch='1' seq='1' */ INSERT INTO transfers.transfer (id, amount) VALUES (4804, 10)" and then "/* sgc: async key='feed-4805' producer='feed-c' epoch='1' seq='1' */ INSERT INTO transfers.transfer (id, amount) VALUES (4805, 10)"
    Then the gateway refuses the second with SQLSTATE "22023" and error code "E-SGC-136"
    And the refusal names the expected sequence number 2
    And the row 4805 of "transfers.transfer" does not exist once the gateway applied the log

  @id:scn~write-intake.producer-session-keeper-refuses-a-gap~1
  # Covers: req~order-asynchronous-writes-of-a-producer~1
  # Covers: uc~write-intake.producer-session-keeper~1
  # Needs: at
  Scenario: Refuse a gap in a producer's sequence as retryable
    When the teller's producer sends "/* sgc: async key='feed-4806' producer='feed-d' epoch='1' seq='1' */ INSERT INTO transfers.transfer (id, amount) VALUES (4806, 10)" and then "/* sgc: async key='feed-4807' producer='feed-d' epoch='1' seq='3' */ INSERT INTO transfers.transfer (id, amount) VALUES (4807, 10)"
    Then the gateway refuses the second with SQLSTATE "55000" and error code "E-SGC-135"
    And the refusal names the expected sequence number 2
    And the row 4807 of "transfers.transfer" does not exist once the gateway applied the log

  @id:scn~write-intake.producer-session-keeper-fences-an-older-epoch~1
  # Covers: req~order-asynchronous-writes-of-a-producer~1
  # Covers: uc~write-intake.producer-session-keeper~1
  # Needs: at
  Scenario: Fence the older epoch of a producer once a newer epoch wrote
    When the teller's producer sends "/* sgc: async key='feed-4808' producer='feed-e' epoch='2' seq='1' */ INSERT INTO transfers.transfer (id, amount) VALUES (4808, 10)" and then "/* sgc: async key='feed-4809' producer='feed-e' epoch='1' seq='2' */ INSERT INTO transfers.transfer (id, amount) VALUES (4809, 10)"
    Then the gateway refuses the second with SQLSTATE "55000" and error code "E-SGC-137"
    And the row 4809 of "transfers.transfer" does not exist once the gateway applied the log

  @id:scn~write-intake.producer-session-keeper-refuses-a-write-beyond-the-in-flight-limit~1
  # Covers: req~order-asynchronous-writes-of-a-producer~1
  # Covers: uc~write-intake.producer-session-keeper~1
  # Needs: at
  Scenario: Refuse a producer's write beyond the in-flight limit as retryable
    Given the gateway's apply of buffered schemas is held
    And the producer "feed-f" of the teller has 3 transactions in "transfers" that wait for the apply, the in-flight limit
    When the teller's producer sends "/* sgc: async key='feed-4814' producer='feed-f' epoch='1' seq='4' */ INSERT INTO transfers.transfer (id, amount) VALUES (4814, 10)"
    Then the gateway refuses it with SQLSTATE "53400" and error code "E-SGC-138"
    And the row 4814 of "transfers.transfer" does not exist once the gateway applied the log
