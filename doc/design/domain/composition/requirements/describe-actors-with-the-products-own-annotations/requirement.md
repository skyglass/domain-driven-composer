# Describe Actors with the Product's Own Annotations

`req~describe-actors-with-the-products-own-annotations~1`

A developer must be able to write an event-sourced actor that is not an aggregate with the product's own annotations (`@EventSourcedActor`, `@ActorMessageHandler`, `@ActorSettings`), without any third-party actor or event-sourcing framework: the composer generates its tables like an aggregate's, and the actor host gives it the same mailbox, recovery, passivation, supervision, deadlines, and once-only effects.

Status: proposed

Covers:
- `feat~composition~1`

Needs: scn
