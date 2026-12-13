# Track Long-Running Work as Operations

`req~track-long-running-work-as-operations~1`

Work that can outlast its request must be answered at once with an operation that the caller can read, wait for
for a bounded time, and cancel. An operation must show whether it is done, and its result or its error in the same
form as every other error answer. A caller must see the operations it started, and an administrator every operation.
A canceled operation must end with an error that says so, and must name what it could not undo. An operation must
expire a fixed time after it is done, and an expired one must say that it expired.

Status: proposed

Covers:
- `feat~domain-driven-composer~1`

Needs: scn

