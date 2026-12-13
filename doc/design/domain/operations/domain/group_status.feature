@domain
Feature: Group Status
  Decides whether an instance is ready and whether it leads.

  @id:scn~domain-group-status_is-ready-while-it-knows-a-leader~1
  # Covers: dom~group-status~1
  # Needs: at
  Scenario: A Follower That Knows Its Leader Is Ready
    Given instance "gw-2" is a "FOLLOWER" that knows leader "gw-1" in term 3
    Then the instance is ready
    And the instance does not lead

  @id:scn~domain-group-status_is-not-ready-without-a-leader~1
  # Covers: dom~group-status~1
  # Needs: at
  Scenario: A Candidate That Knows No Leader Is Not Ready
    Given instance "gw-2" is a "CANDIDATE" that knows no leader in term 4
    Then the instance is not ready

  @id:scn~domain-group-status_leads-when-it-is-the-leader~1
  # Covers: dom~group-status~1
  # Needs: at
  Scenario: The Leader Leads
    Given instance "gw-1" is a "LEADER" that knows leader "gw-1" in term 3
    Then the instance is ready
    And the instance leads

  @id:scn~domain-group-status_a-stopped-peer-is-not-ready~1
  # Covers: dom~group-status~1
  # Needs: at
  Scenario: A Stopped Peer Is Not Ready Even When It Remembers a Leader
    Given instance "gw-3" is a "STOPPED" that knows leader "gw-1" in term 3
    Then the instance is not ready
