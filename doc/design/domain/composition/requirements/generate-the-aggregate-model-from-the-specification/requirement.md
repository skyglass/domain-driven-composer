# Generate the Aggregate Model from the Specification

`req~generate-the-aggregate-model-from-the-specification~1`

The build must generate the annotated aggregate model from the domain specification of a bounded context: from the commands of its model (each with its actor, aggregate, events, and failures) and the types of its glossary, it generates the command and event records and an abstract aggregate base with its identity, its command handlers, and its event-sourcing handlers; the developer writes the business logic in a subclass that a regeneration never overwrites, and a command whose events or aggregate are not specified fails the build.

Status: proposed

Covers:
- `feat~composition~1`

Needs: scn
