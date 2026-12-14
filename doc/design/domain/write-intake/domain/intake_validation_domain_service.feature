@domain
Feature: Intake Validation Domain Service
  Refuses a write only for a name the database certainly refuses, with the database's own SQLSTATE.

  Background:
    Given the catalog has relation "transfers.transfer" with the columns "id, amount"
    And the catalog has relation "transfers.fee" with the columns "id, amount, rate"
    And the catalog has relation "public.note" with the columns "id, text"
    And the catalog has function "pg_catalog.round" taking 1 to 2 arguments
    And the catalog has function "transfers.total" taking at least 1 argument
    And the catalog has type "pg_catalog.numeric"
    And the session's search path is "public, pg_catalog"

  @id:scn~domain-intake-validation-domain-service_refuses-a-relation-the-catalog-does-not-have~1
  # Covers: dom~intake-validation-domain-service~1
  # Needs: at
  Scenario Outline: A Relation No Schema Has Is Refused as an Unknown Table
    When the write "<write>" is validated
    Then it is refused by the check "unknown-table" with SQLSTATE "42P01" naming "<name>"

    Examples:
      | write                                                          | name              |
      | INSERT INTO transfers.transfr (id) VALUES (7)                  | transfers.transfr |
      | UPDATE transfers.transfer SET amount = 1 FROM fees WHERE id = 7 | fees              |

  @id:scn~domain-intake-validation-domain-service_finds-an-unqualified-relation-on-the-search-path~1
  # Covers: dom~intake-validation-domain-service~1
  # Needs: at
  Scenario: An Unqualified Relation Is Found on the Session's Search Path
    When the write "DELETE FROM note WHERE id = 7" is validated
    Then it passes

  @id:scn~domain-intake-validation-domain-service_passes-names-a-path-it-does-not-know-in-full-could-hide~1
  # Covers: dom~intake-validation-domain-service~1
  # Needs: at
  Scenario Outline: An Unqualified Name Passes on a Search Path Not Known in Full or with Temporary Relations
    Given the session's search path is "<path>"
    When the write "DELETE FROM notes WHERE roundd(id) = 7" is validated
    Then it passes

    Examples:
      | path                          |
      | public                        |
      | pg_temp_3, public, pg_catalog |

  @id:scn~domain-intake-validation-domain-service_refuses-a-column-its-relation-does-not-have~1
  # Covers: dom~intake-validation-domain-service~1
  # Needs: at
  Scenario Outline: A Column Its Relation Does Not Have Is Refused as an Unknown Column
    When the write "<write>" is validated
    Then it is refused by the check "unknown-column" with SQLSTATE "42703" naming "<column>"

    Examples:
      | write                                                                   | column |
      | INSERT INTO transfers.transfer (id, colour) VALUES (7, 'red')           | colour |
      | UPDATE transfers.transfer SET amount = 1 WHERE colour = 'red'           | colour |
      | UPDATE transfers.transfer t SET amount = 1 WHERE t.rate = 2             | rate   |
      | DELETE FROM transfers.transfer RETURNING transfers.transfer.colour      | colour |

  @id:scn~domain-intake-validation-domain-service_refuses-a-column-name-several-relations-have~1
  # Covers: dom~intake-validation-domain-service~1
  # Needs: at
  Scenario: A Column Name Two Relations of the Statement Have Is Refused as Ambiguous
    When the write "UPDATE transfers.transfer SET amount = 1 FROM transfers.fee WHERE id = 7" is validated
    Then it is refused by the check "ambiguous-column" with SQLSTATE "42702" naming "id"

  @id:scn~domain-intake-validation-domain-service_passes-a-column-a-join-merges-or-a-qualifier-names~1
  # Covers: dom~intake-validation-domain-service~1
  # Needs: at
  Scenario Outline: A Column Merged by USING, Qualified, or of One Relation Only Passes
    When the write "<write>" is validated
    Then it passes

    Examples:
      | write                                                                                          |
      | UPDATE public.note SET text = 'x' FROM transfers.fee JOIN transfers.transfer USING (id, amount) WHERE amount > 0 |
      | UPDATE transfers.transfer SET amount = f.amount FROM transfers.fee f WHERE transfer.id = f.id   |
      | UPDATE transfers.transfer SET amount = rate FROM transfers.fee f WHERE transfer.id = f.id       |
      | UPDATE transfers.transfer SET amount = 1 WHERE current_user = 'teller' AND transfer IS NOT NULL |

  @id:scn~domain-intake-validation-domain-service_refuses-a-function-no-arity-matches~1
  # Covers: dom~intake-validation-domain-service~1
  # Needs: at
  Scenario Outline: A Function No Function of Its Name and Number of Arguments Matches Is Refused
    When the write "UPDATE transfers.transfer SET amount = <call> WHERE id = 7" is validated
    Then it is refused by the check "unknown-function" with SQLSTATE "42883" naming "<function>"

    Examples:
      | call                    | function |
      | roundd(amount)          | roundd   |
      | round(amount, 2, 3)     | round    |
      | transfers.total()       | total    |
      | pg_catalog.roundd(1, 2) | roundd   |

  @id:scn~domain-intake-validation-domain-service_passes-a-call-with-defaults-variadic-or-a-type-conversion~1
  # Covers: dom~intake-validation-domain-service~1
  # Needs: at
  Scenario Outline: A Call That a Default, VARIADIC, a Type Conversion, or a Field Selection Explains Passes
    When the write "UPDATE transfers.transfer SET amount = <call> WHERE id = 7" is validated
    Then it passes

    Examples:
      | call                         |
      | round(amount)                |
      | transfers.total(1, 2, 3)     |
      | numeric(1.5)                 |
      | colour(transfer)             |
      | coalesce(amount, 0)          |

  @id:scn~domain-intake-validation-domain-service_passes-what-the-catalog-could-not-answer~1
  # Covers: dom~intake-validation-domain-service~1
  # Needs: at
  Scenario: A Name the Catalog Could Not Answer For Passes
    Given the catalog cannot answer for relation "transfers.audit"
    When the write "INSERT INTO transfers.audit (whatever) VALUES (1)" is validated
    Then it passes

  @id:scn~domain-intake-validation-domain-service_passes-the-columns-of-a-scope-it-cannot-resolve~1
  # Covers: dom~intake-validation-domain-service~1
  # Needs: at
  Scenario: The Columns of a Scope the Grammar Cannot Resolve Pass
    When the write "UPDATE transfers.transfer SET amount = 1 FROM (SELECT 7 AS colour) q WHERE id = colour" is validated
    Then it passes
