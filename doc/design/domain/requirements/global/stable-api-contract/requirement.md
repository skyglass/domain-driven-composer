# Stable API Contract

`req~stable-api-contract~1`

Within one major API version, the API must change only in ways an existing client can ignore: new fields, new
optional parameters, and new values of open enumerations. An endpoint that will be removed must say so, and when,
before it is removed. Repeating a state-changing request must be safe: it must change nothing when its state is
already reached, or take an idempotency key, and its answer must say whether it returns the resource, a result, or an
operation.

Status: proposed

Covers:
- `feat~domain-driven-composer~1`

Needs: scn

