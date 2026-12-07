# Read Current State and History Efficiently

`req~read-current-state-and-history-efficiently~1`

Every aggregate root and every entity inside it (`@AggregateMember`, `@EntityId`) must be readable with plain SQL from generated tables written in the events' transaction: a current table with one row per root or entity for fast point reads, a history table with the validity period of every state, and a typed view per event type with one column per payload field, each with the indexes its reads need, so that read-only and analytical queries never parse event payloads or replay events.

Status: proposed

Covers:
- `feat~composition~1`

Needs: scn
