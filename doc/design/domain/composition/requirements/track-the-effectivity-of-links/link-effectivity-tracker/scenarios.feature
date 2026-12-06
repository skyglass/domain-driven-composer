@pending
Feature: link-effectivity-tracker
  A link whose relationship can end, such as the owner of an account, must carry the period in which it is in effect, so that an analyst can ask which relationship held at any past time.

  @id:scn~composition.link-effectivity-tracker-answers-who-owned-an-account-at-a-time~1
  # Covers: req~track-the-effectivity-of-links~1
  # Covers: uc~composition.link-effectivity-tracker~1
  Scenario: Answer who owned an account at a time
    Given account "acc-42" was owned by customer "anna" until 10:00 and by customers "anna" and "bob" since
    When the analyst asks with SQL who owned "acc-42" at 09:00 and at 11:00
    Then the owners are "anna" at 09:00, and "anna" and "bob" at 11:00
