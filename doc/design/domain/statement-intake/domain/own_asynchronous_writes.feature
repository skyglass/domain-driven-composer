@domain
Feature: Own Asynchronous Writes
  Keeps, per schema, the last asynchronous write of a client session whose apply the session has not seen yet.

  @id:scn~domain-own-asynchronous-writes_a-statement-waits-only-for-the-schemas-it-names~1
  # Covers: dom~own-asynchronous-writes~1
  # Needs: at
  Scenario: A Statement Waits Only for the Schemas It Names, for the Last Write of Each
    Given a session whose asynchronous writes went to "transfers" at positions 3 and 5 and to "audit" at position 2
    When a statement names the schemas "transfers, accounts"
    Then it waits for "transfers" up to position 5 only

  @id:scn~domain-own-asynchronous-writes_forgets-an-applied-schema~1
  # Covers: dom~own-asynchronous-writes~1
  # Needs: at
  Scenario: A Schema Is Forgotten Once It Was Applied up to the Session's Last Write
    Given a session whose asynchronous writes went to "transfers" at positions 3 and 5 and to "audit" at position 2
    When the session saw "transfers" applied up to position 5
    Then a statement that names "transfers" waits for nothing

  @id:scn~domain-own-asynchronous-writes_answers-a-late-statement-by-its-kind~1
  # Covers: dom~own-asynchronous-writes~1
  # Needs: at
  Scenario Outline: A Statement Whose Wait Ended at the Timeout Is Answered by Its Kind
    When a "<kind>" statement waited too long for "transfers"
    Then it is answered with "<answer>"

    Examples:
      | kind  | answer                   |
      | READ  | warning W-SGC-120        |
      | WRITE | refusal 55000 E-SGC-121  |
      | DDL   | refusal 55000 E-SGC-121  |
