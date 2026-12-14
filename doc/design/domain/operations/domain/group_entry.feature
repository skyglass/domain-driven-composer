@domain
Feature: Group Entry
  Decides which entries the instance group takes.

  @id:scn~domain-group-entry_takes-metadata-up-to-64-kib~1
  # Covers: dom~group-entry~1
  # Needs: at
  Scenario: An Entry With 64 KiB of Metadata Is Taken
    Given an entry of kind "stream-versions" with key "batch-1" and 65536 bytes of metadata
    Then the entry is taken with its 65536 bytes of metadata

  @id:scn~domain-group-entry_refuses-more-than-64-kib~1
  # Covers: dom~group-entry~1
  # Needs: at
  Scenario: An Entry With More Than 64 KiB of Metadata Is Refused
    Given an entry of kind "stream-versions" with key "batch-2" and 65537 bytes of metadata
    Then the entry is refused with "E-DDC-59" and a mitigation naming object storage
