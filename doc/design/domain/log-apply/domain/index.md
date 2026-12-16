# Log Apply Domain Classes

The domain classes of the log apply that hold business rules, each specified by a `dom` item with one scenario per rule
(ADR-41), run by `DomainClassCucumberTest`.

| Domain class | Item | Scenarios |
|---|---|---|
| [Buffered Apply Batch](buffered_apply_batch.md) | `dom~buffered-apply-batch~1` | [buffered_apply_batch.feature](buffered_apply_batch.feature) |
