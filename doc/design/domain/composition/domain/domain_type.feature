@domain
Feature: Domain Type
  The domain type of a domain field: declared by the field or inferred from its Java type, and always fitting it.

  @id:scn~domain-domain-type_is-inferred-from-its-java-type~1
  # Covers: dom~domain-type~1
  # Needs: at
  Scenario Outline: A Domain Type Is Inferred from Its Java Type
    Given the field "Account.value" of Java type "<java type>" declares no domain type
    When its domain type is resolved
    Then its domain type is "<domain type>"

    Examples:
      | java type         | domain type |
      | java.lang.String  | TEXT        |
      | int               | INTEGER     |
      | java.lang.Long    | INTEGER     |
      | boolean           | BOOLEAN     |
      | java.time.Instant | TIMESTAMP   |
      | java.util.UUID    | UUID        |

  @id:scn~domain-domain-type_keeps-a-declared-type-that-fits~1
  # Covers: dom~domain-type~1
  # Needs: at
  Scenario Outline: A Declared Domain Type That Fits Its Java Type Is Kept
    Given the field "Account.value" of Java type "<java type>" declares the domain type "<declared>"
    When its domain type is resolved
    Then its domain type is "<domain type>"

    Examples:
      | java type            | declared        | domain type   |
      | java.math.BigDecimal | DECIMAL(12,2)   | DECIMAL(12,2) |
      | java.math.BigDecimal | DECIMAL(5,5)    | DECIMAL(5,5)  |
      | java.lang.String     | JSON            | JSON          |
      | java.lang.String     | TEXT            | TEXT          |

  @id:scn~domain-domain-type_a-decimal-names-its-precision-and-scale~1
  # Covers: dom~domain-type~1
  # Needs: at
  Scenario: A Decimal Names Its Precision and Scale
    Given the field "Account.balance" of Java type "java.math.BigDecimal" declares no domain type
    When its domain type is resolved
    Then it is refused with error code "E-COMP-3" naming "Account.balance"

  @id:scn~domain-domain-type_refuses-an-unknown-type~1
  # Covers: dom~domain-type~1
  # Needs: at
  Scenario Outline: An Unknown Domain Type Is Refused
    Given the field "Account.balance" of Java type "java.math.BigDecimal" declares the domain type "<declared>"
    When its domain type is resolved
    Then it is refused with error code "E-COMP-4" naming "Account.balance"

    Examples:
      | declared     |
      | MONEY        |
      | DECIMAL      |
      | DECIMAL(0,0) |
      | DECIMAL(2,3) |

  @id:scn~domain-domain-type_refuses-a-type-that-does-not-fit~1
  # Covers: dom~domain-type~1
  # Needs: at
  Scenario: A Domain Type That Does Not Fit Its Java Type Is Refused
    Given the field "Account.owner" of Java type "java.lang.String" declares the domain type "INTEGER"
    When its domain type is resolved
    Then it is refused with error code "E-COMP-5" naming "Account.owner"

  @id:scn~domain-domain-type_refuses-a-java-type-no-domain-type-stores~1
  # Covers: dom~domain-type~1
  # Needs: at
  Scenario: A Java Type That No Domain Type Stores Is Refused
    Given the field "Account.notes" of Java type "java.lang.StringBuilder" declares no domain type
    When its domain type is resolved
    Then it is refused with error code "E-COMP-2" naming "Account.notes"
