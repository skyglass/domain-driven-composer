@pending
Feature: producer-contract-keeper
  A client submits SQL write statements through its driver over PostgreSQL's protocol. A transaction with fixed
  values is appended to the durable journal and acknowledged with the log it was appended to and its sequence in it;
  a read takes the read route. Options that PostgreSQL's protocol has no field for travel as comment markers,
  /* sgc: <option> */, which every driver passes on and the gateway removes: an idempotency key that makes a
  repeat after a lost connection return the original acknowledgement, and the transaction a write must be applied
  after.

  Background:
    Given the transaction log head is at position 41
    And the default schema of the submission is "SALES"

  @id:scn~write-intake.producer-contract-keeper-runs-a-read-on-postgresql~3
  # Covers: req~producer-contract~3
  # Covers: uc~write-intake.producer-contract-keeper~1
  Scenario: Run a SELECT statement on PostgreSQL instead of appending it
    Given client "orders-service" is authenticated with role SGC_GATEWAY_PRODUCER
    When the client submits "SELECT BALANCE FROM SALES.ACCOUNTS WHERE ID = 1"
    Then the statement takes the route "DELEGATE" with statement class "READ_ONLY"
    And the transaction log head is still at position 41

  @pending
  # Runs with retry-submissions-safely-with-the-java-client (idempotency keys and order-after as markers).
  @id:scn~write-intake.producer-contract-keeper-returns-original-acknowledgement-on-retry~2
  # Covers: req~producer-contract~3
  # Covers: uc~write-intake.producer-contract-keeper~1
  Scenario: Return the original acknowledgement for a repeated submission with the same idempotency key
    Given client "orders-service" is authenticated with role SGC_GATEWAY_PRODUCER
    And the client submitted "/* sgc: idempotency-key=c-0001 */ INSERT INTO SALES.ORDERS VALUES (1, 'open')", acknowledged with log "GLOBAL" and sequence 42
    When the client submits "/* sgc: idempotency-key=c-0001 */ INSERT INTO SALES.ORDERS VALUES (1, 'open')" again
    Then the transaction is acknowledged with the original transaction ID, log "GLOBAL", and sequence 42
    And the transaction log head is still at position 42

  @pending
  # Runs with retry-submissions-safely-with-the-java-client (idempotency keys and order-after as markers).
  @id:scn~write-intake.producer-contract-keeper-rejects-reused-correlation-id~2
  # Covers: req~producer-contract~3
  # Covers: uc~write-intake.producer-contract-keeper~1
  Scenario: Refuse a different submission with a used idempotency key
    Given client "orders-service" is authenticated with role SGC_GATEWAY_PRODUCER
    And the client submitted "/* sgc: idempotency-key=c-0001 */ INSERT INTO SALES.ORDERS VALUES (1, 'open')", acknowledged with log "GLOBAL" and sequence 42
    When the client submits "/* sgc: idempotency-key=c-0001 */ INSERT INTO SALES.ORDERS VALUES (2, 'open')"
    Then the submission is refused with reason "CORRELATION_ID_REUSED"
    And the transaction log head is still at position 42

  @pending
  # Runs with retry-submissions-safely-with-the-java-client (idempotency keys and order-after as markers).
  @id:scn~write-intake.producer-contract-keeper-scopes-correlation-id-to-producer~2
  # Covers: req~producer-contract~3
  # Covers: uc~write-intake.producer-contract-keeper~1
  Scenario: Keep the same idempotency key of two clients apart
    Given client "orders-service" is authenticated with role SGC_GATEWAY_PRODUCER
    And the client submitted "/* sgc: idempotency-key=order-17 */ INSERT INTO SALES.ORDERS VALUES (1, 'open')", acknowledged with log "GLOBAL" and sequence 42
    And client "billing-service" is authenticated with role SGC_GATEWAY_PRODUCER
    When the client submits "/* sgc: idempotency-key=order-17 */ INSERT INTO SALES.INVOICES VALUES (9, 'new')"
    Then the transaction is acknowledged with a new transaction ID, log "GLOBAL", and sequence 43

  @pending
  # Runs with retry-submissions-safely-with-the-java-client (idempotency keys and order-after as markers).
  @id:scn~write-intake.producer-contract-keeper-appends-a-submission-without-a-key-every-time~1
  # Covers: req~producer-contract~3
  # Covers: uc~write-intake.producer-contract-keeper~1
  Scenario: Append a submission without an idempotency key every time it is submitted
    Given client "orders-service" is authenticated with role SGC_GATEWAY_PRODUCER
    When the client submits "INSERT INTO SALES.ORDERS VALUES (1, 'open')" twice without an idempotency key
    Then both submissions are acknowledged, with sequences 42 and 43

  @pending
  # Runs once partition buckets exist: consolidate-partition-buckets-into-the-global-log (maintainer, 2026-12-09).
  @id:scn~write-intake.producer-contract-keeper-places-transaction-after-named-transaction~2
  # Covers: req~producer-contract~3
  # Covers: uc~write-intake.producer-contract-keeper~1
  Scenario: Apply a transaction after the earlier transaction it names
    Given the transaction log has partition buckets
    And client "shop" is authenticated with role SGC_GATEWAY_PRODUCER
    And the client submitted "INSERT INTO SALES.ORDERS (ID, STATUS) VALUES (5, 'new')", acknowledged in the bucket of ID 5 with transaction ID "t-order-5"
    When the client submits "/* sgc: order-after=t-order-5 */ INSERT INTO SALES.ORDER_ITEMS (ID, ORDER_ID) VALUES (900, 5)"
    Then the transaction is acknowledged with log "GLOBAL"
    And the global log holds the order before the order item

  @pending
  # Runs with retry-submissions-safely-with-the-java-client (idempotency keys and order-after as markers).
  @id:scn~write-intake.producer-contract-keeper-rejects-unknown-order-after~2
  # Covers: req~producer-contract~3
  # Covers: uc~write-intake.producer-contract-keeper~1
  Scenario: Refuse a transaction that names an unknown transaction to be applied after
    Given client "shop" is authenticated with role SGC_GATEWAY_PRODUCER
    When the client submits "/* sgc: order-after=t-unknown */ INSERT INTO SALES.ORDER_ITEMS (ID, ORDER_ID) VALUES (900, 5)"
    Then the submission is refused with reason "UNKNOWN_ORDER_AFTER"
    And the transaction log head is still at position 41
