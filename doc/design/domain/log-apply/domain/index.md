# Log Apply Domain Classes

The domain classes of the log apply that hold business rules, each specified by a `dom` item with one scenario per rule
(ADR-41), run by `DomainClassCucumberTest`.

| Domain class | Item | Scenarios |
|---|---|---|
| [Buffered Apply Batch](buffered_apply_batch.md) | `dom~buffered-apply-batch~1` | [buffered_apply_batch.feature](buffered_apply_batch.feature) |
| [Buffered Registration End](buffered_registration_end.md) | `dom~buffered-registration-end~1` | [buffered_registration_end.feature](buffered_registration_end.feature) |
| [Write Deadline](write_deadline.md) | `dom~write-deadline~1` | [write_deadline.feature](write_deadline.feature) |
| [Unchanged Write](unchanged_write.md) | `dom~unchanged-write~1` | [unchanged_write.feature](unchanged_write.feature) |
