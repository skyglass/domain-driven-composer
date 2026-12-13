@pending
Feature: signing-key-refresher
  An administrator removed a leaked signing key in Keycloak and refreshes the gateway's signing keys: every instance
  forgets the tokens it remembered and fetches Keycloak's keys again, so a token of the removed key is refused at once. The refresh is a command of the transaction log, and every other instance follows it as soon as the transaction log
  applies it there.

  Background:
    Given Keycloak signs tokens with keys "key-1" and "key-2"
    And a token signed with key "key-1" was accepted before

  @id:scn~access.signing-key-refresher-refuses-a-removed-key-at-once~1
  # Covers: req~signing-key-refresh~1
  # Covers: uc~access.signing-key-refresher~1
  Scenario: Refuse a token of a removed signing key at once
    Given the administrator removed key "key-1" in Keycloak
    When administrator "ada" refreshes the signing keys
    Then the refresh answers the signing keys "key-2"
    And a token signed with key "key-1" is refused
    And a token signed with key "key-2" is accepted

  @id:scn~access.signing-key-refresher-reaches-every-instance~1
  # Covers: req~signing-key-refresh~1
  # Covers: uc~access.signing-key-refresher~1
  Scenario: Another instance follows the recorded refresh
    Given another gateway instance accepted the token signed with key "key-1" before
    And the administrator removed key "key-1" in Keycloak
    When administrator "ada" refreshes the signing keys
    And the transaction log applies the recorded refresh on the other instance
    Then the other instance refuses a token signed with key "key-1"

  @id:scn~access.signing-key-refresher-is-safe-to-repeat~1
  # Covers: req~signing-key-refresh~1
  # Covers: uc~access.signing-key-refresher~1
  Scenario: A repeated refresh refreshes again
    Given the administrator removed key "key-1" in Keycloak
    And administrator "ada" refreshed the signing keys, but the answer was lost
    When administrator "ada" refreshes the signing keys
    Then the refresh answers the signing keys "key-2"
    And a token signed with key "key-1" is refused

  @id:scn~access.signing-key-refresher-refuses-every-token-while-keycloak-is-down~1
  # Covers: req~signing-key-refresh~1
  # Covers: uc~access.signing-key-refresher~1
  Scenario: Accept no token while Keycloak cannot be reached
    Given Keycloak cannot be reached
    When administrator "ada" refreshes the signing keys
    Then the refresh is refused with "IDENTITY_PROVIDER_UNAVAILABLE"
    And a token signed with key "key-1" is refused
    And the refresh was recorded for the other instances
