# Composition Domain Classes

The domain classes of composition that hold business rules, each specified by a `dom` item with one scenario per rule
(ADR-41), run by `ComposerDomainClassCucumberTest`.

| Domain class | Item | Scenarios |
|---|---|---|
| [Domain Type](domain_type.md) | `dom~domain-type~1` | [domain_type.feature](domain_type.feature) |
| [Aggregate Descriptor](aggregate_descriptor.md) | `dom~aggregate-descriptor~1` | [aggregate_descriptor.feature](aggregate_descriptor.feature) |
