@domain
Feature: Write Mode Marker
  Reads the write mode, and the idempotency key, that a statement's leading ddc: comment chooses.

  @id:scn~domain-write-mode-marker_reads-the-mode-of-a-leading-comment~1
  # Covers: dom~write-mode-marker~1
  # Needs: at
  Scenario Outline: A Leading ddc: Comment Chooses the Write Mode, in Any Letter Case and Spacing
    When the marker of "<statement>" is read
    Then the write mode is "<mode>" without an idempotency key

    Examples:
      | statement                                         | mode         |
      | /* ddc: async */ INSERT INTO t (id) VALUES (1)    | ASYNCHRONOUS |
      | /*DDC:ASYNC*/ INSERT INTO t (id) VALUES (1)       | ASYNCHRONOUS |
      |   /* ddc:  sync */ UPDATE t SET a = 1             | SYNCHRONOUS  |

  @id:scn~domain-write-mode-marker_reads-the-idempotency-key~1
  # Covers: dom~write-mode-marker~1
  # Needs: at
  Scenario: An Asynchronous Marker Carries the Idempotency Key
    When the marker of "/* ddc: async key='pay-4711' */ INSERT INTO t (id) VALUES (1)" is read
    Then the write mode is "ASYNCHRONOUS" with the idempotency key "pay-4711"

  @id:scn~domain-write-mode-marker_finds-no-marker-elsewhere~1
  # Covers: dom~write-mode-marker~1
  # Needs: at
  Scenario Outline: A Statement Without a Leading ddc: Comment Has No Marker
    When the marker of "<statement>" is read
    Then the statement has no marker

    Examples:
      | statement                                          |
      | INSERT INTO t (id) VALUES (1)                      |
      | /* nightly load */ INSERT INTO t (id) VALUES (1)   |
      | INSERT /* ddc: async */ INTO t (id) VALUES (1)     |

  @id:scn~domain-write-mode-marker_refuses-a-marker-it-cannot-read~1
  # Covers: dom~write-mode-marker~1
  # Needs: at
  Scenario Outline: A Leading ddc: Comment That Is No Marker Is Refused
    When the marker of "<statement>" is read
    Then the marker is refused with SQLSTATE "42601" and error code "E-DDC-99"

    Examples:
      | statement                                               |
      | /* ddc: asink */ INSERT INTO t (id) VALUES (1)          |
      | /* ddc: sync key='pay-4711' */ INSERT INTO t (id) VALUES (1) |
      | /* ddc: async key=pay-4711 */ INSERT INTO t (id) VALUES (1)  |
