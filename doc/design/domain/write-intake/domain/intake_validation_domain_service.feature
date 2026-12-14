@domain
Feature: Intake Validation Domain Service
  Refuses a write only for a name, a type, or a literal the database certainly refuses, with the database's own
  SQLSTATE.

  Background:
    Given the catalog has relation "transfers.transfer" with the columns "id integer, amount numeric"
    And the catalog has relation "transfers.fee" with the columns "id integer, amount numeric, rate numeric"
    And the catalog has relation "public.note" with the columns "id integer, text text"
    And the catalog has relation "transfers.card" with the columns "id integer, iban varchar(3), active boolean, opened date, token uuid, details jsonb"
    And the catalog converts the number types "int2, int4, int8, numeric, float8" to each other on assignment
    And the catalog converts "timestamptz" to "date" on assignment
    And the catalog has function "pg_catalog.round" taking 1 to 2 arguments
    And the catalog has function "transfers.total" taking at least 1 argument
    And the catalog has function "pg_catalog.now" taking 0 to 0 arguments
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

  @id:scn~domain-intake-validation-domain-service_refuses-an-expression-its-column-cannot-take~1
  # Covers: dom~intake-validation-domain-service~1
  # Needs: at
  Scenario Outline: An Expression of a Type Its Column Cannot Take Is Refused as the Wrong Type
    When the write "<write>" is validated
    Then it is refused by the check "type" with SQLSTATE "42804" naming "<column>"

    Examples:
      | write                                                                                   | column |
      | UPDATE transfers.transfer SET amount = true WHERE id = 7                                | amount |
      | UPDATE transfers.transfer SET amount = DATE '2026-12-14' WHERE id = 7                   | amount |
      | INSERT INTO transfers.card (id, active) VALUES (7, 1)                                   | active |
      | INSERT INTO transfers.card (id, active) VALUES (7, 'yes'::text)                         | active |
      | UPDATE transfers.card SET active = id WHERE id = 7                                      | active |
      | UPDATE transfers.card SET opened = amount * 2 FROM transfers.transfer t WHERE card.id = t.id | opened |

  @id:scn~domain-intake-validation-domain-service_passes-an-expression-its-column-takes-or-it-cannot-type~1
  # Covers: dom~intake-validation-domain-service~1
  # Needs: at
  Scenario Outline: An Expression Its Column Takes, or One the Grammar Cannot Type, Passes
    When the write "<write>" is validated
    Then it passes

    Examples:
      | write                                                                          |
      | UPDATE transfers.transfer SET amount = 1.5 * id WHERE id = 7                   |
      | INSERT INTO transfers.transfer (id, amount) VALUES (7, CAST(1 AS bigint))      |
      | INSERT INTO transfers.card (id, iban) VALUES (7, 42)                           |
      | INSERT INTO transfers.card (id, opened) VALUES (7, TIMESTAMPTZ '2026-12-14 10:00+00') |
      | UPDATE transfers.card SET opened = now() WHERE id = 7                          |
      | UPDATE transfers.card SET active = id = 7 WHERE id = 7                         |
      | UPDATE transfers.transfer SET amount = NULL WHERE id = 7                       |

  @id:scn~domain-intake-validation-domain-service_refuses-a-literal-its-column-cannot-read~1
  # Covers: dom~intake-validation-domain-service~1
  # Needs: at
  Scenario Outline: A Literal Its Column Cannot Read in Any Session Is Refused, without Repeating It
    When the write "<write>" is validated
    Then it is refused by the check "value" with SQLSTATE "<sqlstate>" naming "<column>"
    And its message does not contain "<literal>"

    Examples:
      | write                                                                  | sqlstate | column  | literal     |
      | INSERT INTO transfers.transfer (id, amount) VALUES (7, 'eleven')       | 22P02    | amount  | eleven      |
      | INSERT INTO transfers.transfer (id, amount) VALUES ('99999999999', 10) | 22003    | id      | 99999999999 |
      | UPDATE transfers.transfer SET id = '7.5' WHERE id = 7                  | 22P02    | id      | 7.5         |
      | INSERT INTO transfers.card (id, iban) VALUES (7, 'DE89')               | 22001    | iban    | DE89        |
      | INSERT INTO transfers.card (id, active) VALUES (7, 'maybe')            | 22P02    | active  | maybe       |
      | INSERT INTO transfers.card (id, token) VALUES (7, 'not-a-uuid')        | 22P02    | token   | not-a-uuid  |
      | INSERT INTO transfers.card (id, details) VALUES (7, '[1, 2,]')         | 22P02    | details | 2,]         |

  @id:scn~domain-intake-validation-domain-service_passes-a-literal-its-column-may-read~1
  # Covers: dom~intake-validation-domain-service~1
  # Needs: at
  Scenario Outline: A Literal Its Column May Read, or Whose Reading Depends on the Session, Passes
    When the write "<write>" is validated
    Then it passes

    Examples:
      | write                                                                    |
      | INSERT INTO transfers.transfer (id, amount) VALUES ('7', ' 10.50 ')      |
      | INSERT INTO transfers.transfer (id, amount) VALUES (7, 'NaN')            |
      | INSERT INTO transfers.card (id, iban) VALUES (7, 'DE   ')                |
      | INSERT INTO transfers.card (id, active) VALUES (7, 'of')                 |
      | INSERT INTO transfers.card (id, opened) VALUES (7, '2026-13-01')         |
      | INSERT INTO transfers.card (id, details) VALUES (7, '[1, 2.5e3, null, {}]') |
