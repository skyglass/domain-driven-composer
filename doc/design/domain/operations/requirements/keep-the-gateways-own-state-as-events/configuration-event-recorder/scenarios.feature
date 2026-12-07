@pending
Feature: configuration-event-recorder
  The gateway must persist its own state (configuration settings, subscribers, the reference role, administrator actions) as event-sourced aggregates with the repositories the composer generates, in the configuration database: every change is an event, the current configuration is the state derived from them, and an administrator can read the configuration as of any past time and rebuild it by replaying.

  @id:scn~operations.configuration-event-recorder-records-a-setting-change-as-an-event~1
  # Covers: req~keep-the-gateways-own-state-as-events~1
  # Covers: uc~operations.configuration-event-recorder~1
  Scenario: Record a setting change as an event
    When administrator "ada" changes setting "promotion-time" from 30 to 60 seconds
    Then the configuration event table holds "SettingChanged" of "promotion-time" by "ada" with the old and the new value
    And every instance uses 60 seconds

  @id:scn~operations.configuration-event-recorder-reads-the-configuration-as-of-a-time~1
  # Covers: req~keep-the-gateways-own-state-as-events~1
  # Covers: uc~operations.configuration-event-recorder~1
  Scenario: Read the configuration as of a time
    Given setting "promotion-time" was 30 seconds until 10:00 and 60 seconds since
    When the administrator reads the configuration as of 09:30
    Then "promotion-time" is 30 seconds

  @id:scn~operations.configuration-event-recorder-rebuilds-the-configuration-from-its-events~1
  # Covers: req~keep-the-gateways-own-state-as-events~1
  # Covers: uc~operations.configuration-event-recorder~1
  Scenario: Rebuild the configuration from its events
    Given several settings were changed
    When the configuration state is rebuilt by replaying its events
    Then it is the same as the stored configuration
