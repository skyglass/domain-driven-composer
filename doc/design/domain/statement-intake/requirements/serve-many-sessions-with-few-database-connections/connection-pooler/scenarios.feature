@pending
Feature: connection-pooler
  The gateway must serve many client sessions in parallel with a bounded number of database connections per login identity, reused between transactions with their session state reset, so that the database serves more clients than it has connections; a token login must stay transparent: the pooled connections of a subject run as its mapped role and are closed when its tokens are no longer valid.

  @id:scn~statement-intake.connection-pooler-serves-many-sessions-with-a-bounded-pool~1
  # Covers: req~serve-many-sessions-with-few-database-connections~1
  # Covers: uc~statement-intake.connection-pooler~1
  Scenario: Serve many sessions with a bounded pool
    Given the pool of role "bank_app" holds at most 10 connections
    When 500 sessions of "bank_app" each run 20 short transactions in parallel through the gateway
    Then every transaction succeeds and the reference never has more than 10 connections of "bank_app"

  @id:scn~statement-intake.connection-pooler-resets-the-session-state-between-transactions~1
  # Covers: req~serve-many-sessions-with-few-database-connections~1
  # Covers: uc~statement-intake.connection-pooler~1
  Scenario: Reset the session state between transactions
    Given a session set "search_path" and a temporary table on a pooled connection
    When another session of the same role gets that connection
    Then it sees the default "search_path" and no temporary table

  @id:scn~statement-intake.connection-pooler-keeps-token-logins-transparent-in-the-pool~1
  # Covers: req~serve-many-sessions-with-few-database-connections~1
  # Covers: uc~statement-intake.connection-pooler~1
  Scenario: Keep token logins transparent in the pool
    Given client "bank-app" logged in with a token whose subject is mapped to role "bank_app"
    When its token expires and is not renewed
    Then its pooled connections are closed and its next statement asks it to log in again
