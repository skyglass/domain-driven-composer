@pending
Feature: unavailable-dependency-operator
  When a system the gateway depends on is unavailable, each part of the product keeps working or stops in the
  one way a design decision defines, a client learns what to do, and recovery applies nothing twice.

  @id:scn~log-operations.unavailable-dependency-operator-continues-without-the-configuration-database~1
  # Covers: req~degraded-operation~1
  # Covers: uc~log-operations.unavailable-dependency-operator~1
  Scenario: Accept writes while the configuration database is unavailable
    Given the configuration database has been unavailable for 5 minutes
    And the maximum cache age of an item that is not a metadata entry is 15 minutes
    When a producer submits a write
    Then the write is acknowledged
    And audit entries are buffered in the Raft log
    And a change of a setting answers 503 with Retry-After

  @id:scn~log-operations.unavailable-dependency-operator-stops-on-an-expired-cache~1
  # Covers: req~degraded-operation~1
  # Covers: uc~log-operations.unavailable-dependency-operator~1
  Scenario: Answer 503 when a needed item is older than its maximum age
    Given the configuration database has been unavailable for 16 minutes
    And the write needs an item that is not a metadata entry
    When a producer submits the write
    Then the answer is 503 with Retry-After
    And nothing is appended

  @id:scn~log-operations.unavailable-dependency-operator-uses-the-data-key-pool~1
  # Covers: req~degraded-operation~1
  # Covers: uc~log-operations.unavailable-dependency-operator~1
  Scenario: Accept writes from the data-key pool while the key service is unavailable
    Given the key service is unavailable
    And the pool holds pre-wrapped data keys for 2 more segments
    When a producer submits writes that fill 2 segments
    Then those writes are acknowledged
    And the next write answers 503 with Retry-After

  @id:scn~log-operations.unavailable-dependency-operator-checks-tokens-from-cached-keys~1
  # Covers: req~degraded-operation~1
  # Covers: uc~log-operations.unavailable-dependency-operator~1
  Scenario Outline: Check a token while Keycloak is unavailable
    Given Keycloak is unavailable
    And the signing key of a client's token is <state>
    When the client submits a write
    Then the answer is <answer>

    Examples:
      | state                     | answer             |
      | cached                    | 202                |
      | not cached                | 503 with Retry-After |

  @id:scn~log-operations.unavailable-dependency-operator-separates-throttling-from-an-outage~1
  # Covers: req~degraded-operation~1
  # Covers: uc~log-operations.unavailable-dependency-operator~1
  Scenario: Treat throttling by object storage as slowness and not as an outage
    Given object storage answers 503 SlowDown
    When a producer submits a write
    Then the write is acknowledged after a backoff
    And the throttle metric rises
    And the instance is not reported as DEGRADED

  @id:scn~log-operations.unavailable-dependency-operator-stops-without-journal-storage~1
  # Covers: req~degraded-operation~1
  # Covers: uc~log-operations.unavailable-dependency-operator~1
  Scenario: Answer 503 when the transaction log's own object storage is unavailable
    Given the transaction log is stored in S3
    And object storage is unavailable
    When a producer submits a write
    Then the answer is 503 with Retry-After
    And apply continues from what is stored

  @id:scn~log-operations.unavailable-dependency-operator-pauses-tiering~1
  # Covers: req~degraded-operation~1
  # Covers: uc~log-operations.unavailable-dependency-operator~1
  Scenario: Pause tiering while object storage is unavailable
    Given object storage is used only for tiering
    And it is unavailable
    When a producer submits a write
    Then the write is acknowledged
    And tiering pauses
    And a free-space alert follows when local volumes grow

  @id:scn~log-operations.unavailable-dependency-operator-accepts-writes-without-the-reference~1
  # Covers: req~degraded-operation~1
  # Covers: uc~log-operations.unavailable-dependency-operator~1
  Scenario: Accept a new statement shape while the reference is unavailable
    Given the reference database is unavailable
    And the grant snapshot is within its maximum age
    When a producer submits a write of a statement shape not seen before
    Then the grant snapshot decides
    And the write is acknowledged
    And subscribers wait, because the reference applies first

  @id:scn~log-operations.unavailable-dependency-operator-refuses-delegated-statements-without-the-reference~1
  # Covers: req~degraded-operation~1
  # Covers: uc~log-operations.unavailable-dependency-operator~1
  Scenario: Answer 503 for a delegated statement while the reference is unavailable
    Given the reference database is unavailable
    When a client sends a delegated statement
    Then the answer is 503 with Retry-After

  @id:scn~log-operations.unavailable-dependency-operator-stops-without-a-raft-majority~1
  # Covers: req~degraded-operation~1
  # Covers: uc~log-operations.unavailable-dependency-operator~1
  Scenario: Stop only the group that lost its Raft majority
    Given a Raft group has lost its majority
    When a producer submits a write for that group
    Then the answer is 503 with Retry-After
    And writes for other groups are acknowledged
    And status stays readable

  @id:scn~log-operations.unavailable-dependency-operator-bounds-a-stale-resolution~1
  # Covers: req~degraded-operation~1
  # Covers: uc~log-operations.unavailable-dependency-operator~1
  Scenario Outline: Use a last-known endpoint only while it can be trusted
    Given the DNS resolver is unavailable for a target that was authenticated before
    And the last-known endpoint <identity> the configured TLS identity validation
    And the stale-resolution interval <interval>
    When apply connects to the target
    Then the connection is <result>

    Examples:
      | identity    | interval       | result  |
      | passes      | has not passed | used    |
      | passes      | has passed     | refused |
      | does not pass | has not passed | refused |

  @id:scn~log-operations.unavailable-dependency-operator-retries-safely~1
  # Covers: req~degraded-operation~1
  # Covers: uc~log-operations.unavailable-dependency-operator~1
  Scenario: Retry a write that got 503 with the same idempotency key
    Given a write got 503 with Retry-After, and nothing was appended
    When the dependency is back and the producer repeats the write with the same Idempotency-Key
    Then the write is acknowledged once

  @id:scn~log-operations.unavailable-dependency-operator-does-not-flap~1
  # Covers: req~degraded-operation~1
  # Covers: uc~log-operations.unavailable-dependency-operator~1
  Scenario: Change a mode only after consecutive results
    Given a dependency counts as unavailable after 6 failed probes, and as available after 3 successful ones
    When 5 probes fail and the next one succeeds
    Then the dependency has stayed available
    And no mode has changed

  @id:scn~log-operations.unavailable-dependency-operator-ignores-clock-corrections~1
  # Covers: req~degraded-operation~1
  # Covers: uc~log-operations.unavailable-dependency-operator~1
  Scenario: Measure time in a mode without the wall clock
    Given a dependency has been unavailable for 5 minutes
    When the wall clock is set back by 2 hours
    Then the elapsed time of the mode is still 5 minutes
    And the maximum cache age expires when it would have without the correction

  @id:scn~log-operations.unavailable-dependency-operator-keeps-an-expiry-after-a-restart~1
  # Covers: req~degraded-operation~1
  # Covers: uc~log-operations.unavailable-dependency-operator~1
  Scenario: Restore an expiry conservatively after a restart
    Given an item's persisted expiry is earlier than the current wall clock, or cannot be compared
    When the instance restarts
    Then the item counts as expired
    And a write that needs it answers 503 with Retry-After until it is read again

  @id:scn~log-operations.unavailable-dependency-operator-stays-ready-while-degraded~1
  # Covers: req~degraded-operation~1
  # Covers: uc~log-operations.unavailable-dependency-operator~1
  Scenario: Report DEGRADED and stay ready while writes can be accepted
    Given the key service and the reference database are unavailable
    And the instance can still accept writes
    When an operator reads the instance's health
    Then the status is DEGRADED, naming both dependencies
    And the instance stays ready

  @id:scn~log-operations.unavailable-dependency-operator-recovers-without-applying-twice~1
  # Covers: req~degraded-operation~1
  # Covers: uc~log-operations.unavailable-dependency-operator~1
  Scenario: Resume waiting work when a dependency returns
    Given audit entries are buffered, tiering is paused, and applies are waiting
    When the dependencies are available again
    Then the buffered audit entries are written in order
    And caches are refreshed, and the data-key pool is refilled
    And paused work resumes
    And nothing is applied twice
