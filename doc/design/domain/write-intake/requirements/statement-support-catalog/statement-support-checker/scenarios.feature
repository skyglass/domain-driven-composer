@pending
Feature: statement-support-checker
  Every form of the statement inventory has a verdict in the catalog, and the gateway answers as the catalog says.

  @id:scn~write-intake.statement-support-checker-answers-a-supported-form-as-the-catalog-says~1
  # Covers: req~statement-support-catalog~1
  # Covers: uc~write-intake.statement-support-checker~1
  Scenario Outline: Accept a supported statement form as the catalog says
    Given the catalog says the form "<form>" is supported as "<verdict>"
    When client "orders-service" submits "<example>"
    Then the transaction is acknowledged and logged as "<verdict>"

    Examples:
      | form                   | verdict    | example                                                                 |
      | INSERT VALUES          | BATCHABLE  | INSERT INTO SALES.ORDERS (ID, STATUS) VALUES (7, 'new')                  |
      | UPDATE by key          | ORDERED    | UPDATE SALES.ORDERS SET STATUS = 'paid' WHERE ID = 7                     |
      | CURRENT_TIMESTAMP      | PINNED     | UPDATE SALES.ORDERS SET PAID_AT = CURRENT_TIMESTAMP WHERE ID = 7         |

  @id:scn~write-intake.statement-support-checker-refuses-an-unsupported-form-as-the-catalog-says~1
  # Covers: req~statement-support-catalog~1
  # Covers: uc~write-intake.statement-support-checker~1
  Scenario Outline: Refuse an unsupported statement form with the catalog's reason
    Given the catalog says the form "<form>" is refused with "<reason>"
    When client "orders-service" submits "<example>"
    Then the answer is a problem detail with status 422 and reason "<reason>"
    And nothing is appended

    Examples:
      | form                   | reason                   | example                                                     |
      | CREATE TABLE           | DDL_NOT_ACCEPTED         | CREATE TABLE SALES.T (ID DECIMAL(18,0))                      |
      | caller function        | NOT_PROVEN_DETERMINISTIC | UPDATE SALES.ORDERS SET OWNER = CURRENT_USER WHERE ID = 7    |
      | IMPORT into a logged table | NOT_TRANSACTIONAL | IMPORT INTO SALES.ORDERS FROM CSV AT 'https://h' FILE 'o.csv' |

  @id:scn~write-intake.statement-support-checker-catalog-covers-the-inventory~1
  # Covers: req~statement-support-catalog~1
  # Covers: uc~write-intake.statement-support-checker~1
  Scenario: The catalog gives a verdict for at least 90% of the statement inventory
    Given the statement inventory of the supported PostgreSQL version
    When the catalog is generated from the scenarios
    Then at least 90% of the inventory's forms and functions have a verdict with a reason, an example, and an alternative
    And every form without a verdict is listed by name
