@pending
Feature: target-resumer
  Resume a halted target.

  @id:scn~log-apply.target-resumer-resumes-a-halted-target~1
  # Covers: req~data-error-policy~2
  # Covers: uc~log-apply.target-resumer~1
  Scenario: Resume a halted target
    Given target "dr" is halted at log position 42 and the cause is fixed
    When administrator "alice" resumes target "dr"
    Then target "dr" applies from log position 42 again
