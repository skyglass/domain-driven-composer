Feature: neutral-protocol-session-server
  The gateway must serve a protocol of its own that works the same for every database provider: a client logs in with its own database password, its access token, or its client ID and secret, names the protocol version it speaks, and runs statements, batches, prepared statements, chunked fetches, cancels, transactions, attributes, and metadata queries, which the schema's provider runs in a session of the client's own login; a refused login, an unknown version, a browser page's handshake, a first message other than the login, and an oversized message are refused with an error code and a mitigation; its sessions share the session limit and the drain of the database's own protocol.

  Background:
    Given the DBA created role "teller" with a password
    And the DBA created the schemas "accounts" and "transfers" with the teller's grants

  @id:scn~statement-intake.neutral-protocol-session-server-logs-in-with-a-database-password~1
  # Covers: req~serve-a-database-neutral-protocol~1
  # Covers: uc~statement-intake.neutral-protocol-session-server~1
  # Needs: at
  Scenario: Log in with a database password and read an account
    Given the account 1 holds 250
    When a teller logs in through the WebSocket protocol with the teller's database password, as client "teller-desk" 1.2 with driver "sgc-test"
    And the teller executes "SELECT balance FROM accounts.account WHERE id = 1"
    Then the login answers with protocol version 1 and the provider "postgresql"
    And the result has the column "balance" of type "NUMERIC" and the row 250
    And the gateway's log names the client "teller-desk" 1.2 and the driver "sgc-test" of the session

  @id:scn~statement-intake.neutral-protocol-session-server-forwards-an-access-token~1
  # Covers: req~serve-a-database-neutral-protocol~1
  # Covers: uc~statement-intake.neutral-protocol-session-server~1
  # Needs: at
  Scenario: Forward a client's access token to the provider
    When client "bank-app" logs in through the WebSocket protocol as "bank_app" with its access token
    Then the provider opens a session of role "bank_app" with that access token

  @id:scn~statement-intake.neutral-protocol-session-server-exchanges-a-client-secret~1
  # Covers: req~serve-a-database-neutral-protocol~1
  # Covers: uc~statement-intake.neutral-protocol-session-server~1
  # Needs: at
  Scenario: Exchange a client secret for the client's token
    When client "bank-app" logs in through the WebSocket protocol with its client ID and secret
    Then the provider opens a session of role "bank-app" with the token the realm issued for that secret, never with the secret

  @id:scn~statement-intake.neutral-protocol-session-server-refuses-an-invalid-token~1
  # Covers: req~serve-a-database-neutral-protocol~1
  # Covers: uc~statement-intake.neutral-protocol-session-server~1
  # Needs: at
  Scenario: Refuse a login with an expired access token
    When client "bank-app" logs in through the WebSocket protocol as "bank_app" with an expired access token
    Then the login is refused with an error code "E-SGC-34" whose mitigation asks for a fresh access token
    And the provider opened no session

  @id:scn~statement-intake.neutral-protocol-session-server-refuses-an-unknown-protocol-version~1
  # Covers: req~serve-a-database-neutral-protocol~1
  # Covers: uc~statement-intake.neutral-protocol-session-server~1
  # Needs: at
  Scenario: Refuse an unknown protocol version
    When a teller logs in through the WebSocket protocol with protocol version 7
    Then the login is refused with an error code whose mitigation names the protocol versions the gateway serves
    And the provider opened no session

  @id:scn~statement-intake.neutral-protocol-session-server-refuses-a-browser-origin~1
  # Covers: req~serve-a-database-neutral-protocol~1
  # Covers: uc~statement-intake.neutral-protocol-session-server~1
  # Needs: at
  Scenario: Refuse the handshake of a browser page
    Given the installation allows the browser origin "https://console.rewind-bank.example"
    When a web page of "https://evil.example" opens the WebSocket protocol
    And a web page of "https://console.rewind-bank.example" opens the WebSocket protocol
    Then the handshake from "https://evil.example" is refused with HTTP status 403 and an error code whose mitigation names the allowed origins
    And the handshake from "https://console.rewind-bank.example" is accepted

  @id:scn~statement-intake.neutral-protocol-session-server-refuses-a-statement-before-the-login~1
  # Covers: req~serve-a-database-neutral-protocol~1
  # Covers: uc~statement-intake.neutral-protocol-session-server~1
  # Needs: at
  Scenario: Refuse a statement before the login
    When a client opens the WebSocket protocol and executes "SELECT 1" without logging in
    Then the answer is an error code whose mitigation says to log in first, and the gateway closes the connection

  @id:scn~statement-intake.neutral-protocol-session-server-ends-a-session-on-an-oversized-message~1
  # Covers: req~serve-a-database-neutral-protocol~1
  # Covers: uc~statement-intake.neutral-protocol-session-server~1
  # Needs: at
  Scenario: End a session that sends an oversized message
    Given the installation limits a message to 1000 bytes
    And a teller is logged in through the WebSocket protocol
    When the teller sends a message of 2000 bytes
    Then the gateway closes the connection with the status "message too large" and an error code
    And the provider's session of the teller is closed

  @id:scn~statement-intake.neutral-protocol-session-server-fetches-a-large-result-in-chunks~1
  # Covers: req~serve-a-database-neutral-protocol~1
  # Covers: uc~statement-intake.neutral-protocol-session-server~1
  # Needs: at
  Scenario: Fetch a large result in chunks
    Given a teller is logged in through the WebSocket protocol
    When the teller executes "SELECT n FROM generate_series(1, 2500) AS n" with a first chunk of 1000 rows
    And the teller fetches the rest of the result in chunks of 1000 rows
    Then the teller received 2500 rows in 3 chunks, in order
    And the result is closed, so its handle is unknown afterwards

  @id:scn~statement-intake.neutral-protocol-session-server-runs-batches-and-prepared-statements~1
  # Covers: req~serve-a-database-neutral-protocol~1
  # Covers: uc~statement-intake.neutral-protocol-session-server~1
  # Needs: at
  Scenario: Run a batch and a prepared statement
    Given a teller is logged in through the WebSocket protocol
    When the teller executes the batch "INSERT INTO accounts.account (id) VALUES (10)" and "INSERT INTO accounts.account (id) VALUES (11)"
    And the teller prepares "UPDATE accounts.account SET balance = ? WHERE id = ?" and executes it with 75 and 10, then with 80 and 11
    Then the batch answers the row counts 1 and 1
    And the prepared statement answers the row count 1 each time
    And the accounts 10 and 11 hold 75 and 80

  @id:scn~statement-intake.neutral-protocol-session-server-runs-a-transaction-by-its-attributes~1
  # Covers: req~serve-a-database-neutral-protocol~1
  # Covers: uc~statement-intake.neutral-protocol-session-server~1
  # Needs: at
  Scenario: Run transactions and set the current schema by the session's attributes
    Given a teller is logged in through the WebSocket protocol
    When the teller sets the attributes autocommit false and current schema "accounts"
    And the teller executes "INSERT INTO account (id) VALUES (20)" and rolls back
    And the teller executes "INSERT INTO account (id) VALUES (21)" and commits
    Then the session's attributes are autocommit false and current schema "accounts"
    And the account 21 exists and the account 20 does not

  @id:scn~statement-intake.neutral-protocol-session-server-answers-metadata~1
  # Covers: req~serve-a-database-neutral-protocol~1
  # Covers: uc~statement-intake.neutral-protocol-session-server~1
  # Needs: at
  Scenario: Answer the tables of a schema
    Given a teller is logged in through the WebSocket protocol
    When the teller asks for the tables of the schema "accounts"
    Then the answer lists the table "account"

  @id:scn~statement-intake.neutral-protocol-session-server-cancels-a-running-statement~1
  # Covers: req~serve-a-database-neutral-protocol~1
  # Covers: uc~statement-intake.neutral-protocol-session-server~1
  # Needs: at
  Scenario: Cancel a running statement
    Given a teller is logged in through the WebSocket protocol
    When the teller executes "SELECT pg_sleep(30)" and cancels it a moment later
    Then the statement ends within 5 seconds with an error whose SQLSTATE is "57014"
    And the teller's session still answers "SELECT 1"

  @id:scn~statement-intake.neutral-protocol-session-server-closes-a-dropped-session~1
  # Covers: req~serve-a-database-neutral-protocol~1
  # Covers: uc~statement-intake.neutral-protocol-session-server~1
  # Needs: at
  Scenario: Close the provider's session when the client's connection drops
    Given a teller is logged in through the WebSocket protocol
    When the teller's connection drops without a disconnect
    Then the provider's session of the teller is closed
    And the instance has no open session

  @id:scn~statement-intake.neutral-protocol-session-server-ends-a-session-when-its-token-expires~1
  # Covers: req~serve-a-database-neutral-protocol~1
  # Covers: uc~statement-intake.neutral-protocol-session-server~1
  # Needs: at
  Scenario: End a session when its access token expires
    Given client "bank-app" logged in through the WebSocket protocol as "bank_app" with an access token that expires in 60 seconds
    When the access token expires
    Then the gateway ends the session with a message that carries the error code "E-SGC-35"

  @id:scn~statement-intake.neutral-protocol-session-server-shares-the-session-limit~1
  # Covers: req~serve-a-database-neutral-protocol~1
  # Covers: uc~statement-intake.neutral-protocol-session-server~1
  # Needs: at
  Scenario: Share the session limit with the database's own protocol
    Given the instance takes at most 2 sessions of both protocols together
    And a teller is logged in through the database's own protocol
    And a teller is logged in through the WebSocket protocol
    When another teller logs in through the WebSocket protocol
    Then the login is refused with SQLSTATE "53300" and the error code "E-SGC-41"
    And the instance counts 1 open session of each protocol

  @id:scn~statement-intake.neutral-protocol-session-server-drains-its-sessions~1
  # Covers: req~serve-a-database-neutral-protocol~1
  # Covers: uc~statement-intake.neutral-protocol-session-server~1
  # Needs: at
  Scenario: End an idle session at once and let a transaction commit when the instance drains
    Given a teller is logged in through the WebSocket protocol and runs no statement
    And another teller is logged in through the WebSocket protocol and has begun a transaction
    When the instance drains
    And the other teller commits the transaction
    Then the idle teller's session ends at once with a message that carries the error code "E-SGC-42"
    And the commit succeeds, and then the other teller's session ends with "E-SGC-42"
