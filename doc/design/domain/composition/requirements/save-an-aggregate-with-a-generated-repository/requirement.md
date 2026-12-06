# Save an Aggregate with a Generated Repository

`req~save-an-aggregate-with-a-generated-repository~1`

A client application must save an aggregate through its generated domain repository: its new events are appended to its stream at the next versions, with their JSON payload, and its state row is written, in one transaction; a save based on another version than the stream's is refused without writing anything, and a repeated save with the same idempotency key stores nothing new and gives the same answer.

Status: proposed

Covers:
- `feat~composition~1`

Needs: scn
