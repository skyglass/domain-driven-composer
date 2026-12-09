Feature: schema-lister
  Every client logged in through the gateway must be able to list the schemas' declarations with SQL, with how the gateway treats each schema, on which reference, and who declared it when.

  @id:scn~statement-intake.schema-lister-lists-the-declarations~1
  # Covers: req~declare-each-schemas-configuration~1
  # Covers: uc~statement-intake.schema-lister~1
  # Needs: at
  Scenario: List the declarations with their columns
    Given the DBA created role "teller" with a password, and schema "accounts" owned by "teller"
    And the teller declared schema "accounts"
    When the teller lists the declarations with "SHOW GATEWAY SCHEMAS"
    Then the result has the columns "schema", "mode", "reference", "declared_by", and "declared_at"
    And it lists schema "accounts" as "PASS_THROUGH" on reference "rewind-bank", declared by "teller"
