# Describe Aggregates with Annotations

`req~describe-aggregates-with-annotations~1`

A developer must be able to describe the aggregates of an application with Java annotations (aggregate, identity, field and its type, command, domain event and its version, the channels of an event) and get a JSON domain schema from the build; a description that cannot be persisted must fail the build with an error that names the class, the member, and what to change.

Status: proposed

Covers:
- `feat~composition~1`

Needs: scn
