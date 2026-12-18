@domain
Feature: Producer Sessions
  Takes a producer's asynchronous writes into a schema only in its sequence, fences an older epoch, and bounds the
  writes in flight.

  Background:
    Given producers may have 3 transactions in flight

  @id:scn~domain-producer-sessions_takes-the-next-sequence-number~1
  # Covers: dom~producer-sessions~1
  # Needs: at
  Scenario: The Next Sequence Number Is Taken
    Given the producer "feed" of the teller took the sequence numbers 1, 2 of epoch 1 in "transfers"
    When the producer "feed" of the teller writes the sequence number 3 of epoch 1 into "transfers"
    Then the write is taken

  @id:scn~domain-producer-sessions_refuses-a-number-out-of-sequence~1
  # Covers: dom~producer-sessions~1
  # Needs: at
  Scenario Outline: A Number Out of Sequence Is Refused, Naming the Expected One
    Given the producer "feed" of the teller took the sequence numbers 1, 2 of epoch 1 in "transfers"
    When the producer "feed" of the teller writes the sequence number <number> of epoch 1 into "transfers"
    Then the write is refused with SQLSTATE "<sqlstate>" and error code "<code>", naming the expected number 3

    Examples:
      | number | sqlstate | code      |
      | 2      | 22023    | E-SGC-136 |
      | 5      | 55000    | E-SGC-135 |

  @id:scn~domain-producer-sessions_fences-an-older-epoch~1
  # Covers: dom~producer-sessions~1
  # Needs: at
  Scenario: A Higher Epoch Starts at 1 and Fences the Older One
    Given the producer "feed" of the teller took the sequence numbers 1, 2 of epoch 1 in "transfers"
    When the producer "feed" of the teller writes the sequence number 1 of epoch 2 into "transfers"
    Then the write is taken
    And the sequence number 3 of epoch 1 is refused with SQLSTATE "55000" and error code "E-SGC-137"

  @id:scn~domain-producer-sessions_starts-a-higher-epoch-at-one~1
  # Covers: dom~producer-sessions~1
  # Needs: at
  Scenario: A Higher Epoch That Does Not Start at 1 Is a Gap
    Given the producer "feed" of the teller took the sequence numbers 1 of epoch 1 in "transfers"
    When the producer "feed" of the teller writes the sequence number 2 of epoch 2 into "transfers"
    Then the write is refused with SQLSTATE "55000" and error code "E-SGC-135", naming the expected number 1

  @id:scn~domain-producer-sessions_bounds-the-writes-in-flight~1
  # Covers: dom~producer-sessions~1
  # Needs: at
  Scenario: A Write Beyond the In-Flight Limit Is Refused Until the Apply Frees One
    Given the producer "feed" of the teller took the sequence numbers 1, 2, 3 of epoch 1 in "transfers"
    When the producer "feed" of the teller writes the sequence number 4 of epoch 1 into "transfers"
    Then the write is refused with SQLSTATE "53400" and error code "E-SGC-138"
    And after the apply of the first of them, the sequence number 4 of epoch 1 is taken

  @id:scn~domain-producer-sessions_keeps-each-schema-and-role-apart~1
  # Covers: dom~producer-sessions~1
  # Needs: at
  Scenario: Each Schema and Each Role Keeps Its Own Sequence of a Producer
    Given the producer "feed" of the teller took the sequence numbers 1, 2 of epoch 1 in "transfers"
    When the producer "feed" of the teller writes the sequence number 1 of epoch 1 into "accounts"
    And the producer "feed" of the auditor writes the sequence number 1 of epoch 1 into "transfers"
    Then both writes are taken
