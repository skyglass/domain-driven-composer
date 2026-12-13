@pending
Feature: dpop-token-verifier
  A confidential client proves with every request that it holds the key its token is bound to.

  @id:scn~access.dpop-token-verifier-accepts-a-bound-token-with-its-proof~1
  # Covers: req~dpop-bound-client-tokens~1
  # Covers: uc~access.dpop-token-verifier~1
  Scenario: Accept a bound token with a fresh proof
    Given producer "orders-service" has an access token bound to its key
    When the producer sends a request with the token and a fresh proof signed with that key
    Then the request is authorized

  @id:scn~access.dpop-token-verifier-refuses-an-unbound-token~1
  # Covers: req~dpop-bound-client-tokens~1
  # Covers: uc~access.dpop-token-verifier~1
  Scenario: Refuse a producer token without a binding
    Given producer "orders-service" has an access token that is not bound to a key
    When the producer sends a request with the token
    Then the answer status is 401

  @id:scn~access.dpop-token-verifier-refuses-a-replayed-proof~1
  # Covers: req~dpop-bound-client-tokens~1
  # Covers: uc~access.dpop-token-verifier~1
  Scenario: Refuse a proof that was already used
    Given producer "orders-service" sent a request with a proof
    When the same proof is sent again with another request
    Then the answer status is 401
