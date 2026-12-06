# Generate the Tables of an Aggregate

`req~generate-the-tables-of-an-aggregate~1`

The build must generate, in the dialect of the chosen database plugin, a Flyway migration that creates the event table (partitioned by the time an event is recorded), the state table with one typed column per field and the validity period of every state, and the outbox of each aggregate, so that the developer writes no DDL.

Status: proposed

Covers:
- `feat~composition~1`

Needs: scn
