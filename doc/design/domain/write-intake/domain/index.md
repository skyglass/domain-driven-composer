# Write Intake Domain Classes

The domain classes of write intake that hold business rules, each specified by a `dom` item with one scenario per
rule (ADR-41), run by `DomainClassCucumberTest`.

| Domain class | Item | Scenarios |
|---|---|---|
| [Intake Validation Domain Service](intake_validation_domain_service.md) | `dom~intake-validation-domain-service~1` | [intake_validation_domain_service.feature](intake_validation_domain_service.feature) |
