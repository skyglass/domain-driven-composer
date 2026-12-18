@domain
Feature: Write Mode Marker
  Reads the write mode, and the idempotency key, that a statement's leading sgc: comment chooses.

  @id:scn~domain-write-mode-marker_reads-the-mode-of-a-leading-comment~1
  # Covers: dom~write-mode-marker~1
  # Needs: at
  Scenario Outline: A Leading sgc: Comment Chooses the Write Mode, in Any Letter Case and Spacing
    When the marker of "<statement>" is read
    Then the write mode is "<mode>" without an idempotency key

    Examples:
      | statement                                         | mode         |
      | /* sgc: async */ INSERT INTO t (id) VALUES (1)    | ASYNCHRONOUS |
      | /*SGC:ASYNC*/ INSERT INTO t (id) VALUES (1)       | ASYNCHRONOUS |
      |   /* sgc:  sync */ UPDATE t SET a = 1             | SYNCHRONOUS  |

  @id:scn~domain-write-mode-marker_reads-the-idempotency-key~1
  # Covers: dom~write-mode-marker~1
  # Needs: at
  Scenario: An Asynchronous Marker Carries the Idempotency Key
    When the marker of "/* sgc: async key='pay-4711' */ INSERT INTO t (id) VALUES (1)" is read
    Then the write mode is "ASYNCHRONOUS" with the idempotency key "pay-4711"

  @id:scn~domain-write-mode-marker_finds-no-marker-elsewhere~1
  # Covers: dom~write-mode-marker~1
  # Needs: at
  Scenario Outline: A Statement Without a Leading sgc: Comment Has No Marker
    When the marker of "<statement>" is read
    Then the statement has no marker

    Examples:
      | statement                                          |
      | INSERT INTO t (id) VALUES (1)                      |
      | /* nightly load */ INSERT INTO t (id) VALUES (1)   |
      | INSERT /* sgc: async */ INTO t (id) VALUES (1)     |

  @id:scn~domain-write-mode-marker_refuses-a-marker-it-cannot-read~1
  # Covers: dom~write-mode-marker~1
  # Needs: at
  Scenario Outline: A Leading sgc: Comment That Is No Marker Is Refused
    When the marker of "<statement>" is read
    Then the marker is refused with SQLSTATE "42601" and error code "E-SGC-99"

    Examples:
      | statement                                               |
      | /* sgc: asink */ INSERT INTO t (id) VALUES (1)          |
      | /* sgc: sync key='pay-4711' */ INSERT INTO t (id) VALUES (1) |
      | /* sgc: async key=pay-4711 */ INSERT INTO t (id) VALUES (1)  |
      | /* sgc: async producer='feed' seq='1' */ INSERT INTO t (id) VALUES (1) |
      | /* sgc: async producer='feed' epoch='1' seq='0' */ INSERT INTO t (id) VALUES (1) |
      | /* sgc: async deadline='soon' */ INSERT INTO t (id) VALUES (1) |
      | /* sgc: sync deadline='5 s' */ INSERT INTO t (id) VALUES (1) |

  @id:scn~domain-write-mode-marker_reads-the-producer-and-the-deadline~1
  # Covers: dom~write-mode-marker~1
  # Needs: at
  Scenario: An Asynchronous Marker Carries the Producer, Its Epoch and Sequence Number, and the Deadline
    When the marker of "/* sgc: async key='feed-17' producer='payments-feed' epoch='2' seq='17' deadline='5 s' */ INSERT INTO t (id) VALUES (1)" is read
    Then the write mode is "ASYNCHRONOUS" with the idempotency key "feed-17"
    And the producer is "payments-feed" with the epoch 2 and the sequence number 17
    And the deadline is 5 seconds
