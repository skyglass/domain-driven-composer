@domain
Feature: Asynchronous Write Acceptance Domain Service
  Takes a write asynchronously only in a form whose answer is its row count alone.

  @id:scn~domain-asynchronous-write-acceptance-domain-service_takes-a-plain-write~1
  # Covers: dom~asynchronous-write-acceptance~1
  # Needs: at
  Scenario: A Plain Write Is Taken Asynchronously
    Given the grammar finds a plain write
    When the write is offered asynchronously
    Then the write is taken asynchronously

  @id:scn~domain-asynchronous-write-acceptance-domain-service_refuses-any-other-form~1
  # Covers: dom~asynchronous-write-acceptance~1
  # Needs: at
  Scenario Outline: Any Other Form Is Refused as Not Supported
    Given the grammar finds a statement of kind "<kind>" that is no plain write
    When the write is offered asynchronously
    Then the write is refused asynchronously with SQLSTATE "0A000" and error code "E-SGC-93"

    Examples:
      | kind  | why                                              |
      | WRITE | an INSERT ... SELECT, or a write with RETURNING |
      | DDL   | a TRUNCATE                                       |
