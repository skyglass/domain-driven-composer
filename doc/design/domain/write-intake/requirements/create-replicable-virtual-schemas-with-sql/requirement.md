# Create Replicable Virtual Schemas with SQL

`req~create-replicable-virtual-schemas-with-sql~1`

A client declares a replicable virtual schema with SQL through the gateway, in the syntax of a materialized virtual
schema: `CREATE REPLICABLE VIRTUAL SCHEMA <schema> USING POSTGRESQL AT <connection> [, <connection> ...]`, the reference
first; a connection the gateway does not know is refused with its reason, and subscribers can be named once
`add-postgresql-database-subscriptions` registers them. When the reference does not hold the schema, the gateway creates it
in the client's own session, so PostgreSQL's grants decide; a schema that already holds tables is refused until `BASED ON`
can copy it. The statement declares it logged at one journal position and starts its reconciliation, so every
database holds the same schema at the same structure version. It answers once the schema is ready on every database, or,
with `/* ddc: async */`, once the declaration is in the transaction log. `DROP REPLICABLE VIRTUAL SCHEMA` ends the
declaration. A statement inside an open transaction, by a client whose PostgreSQL user holds no write privilege on the
schema, naming a schema that is not empty, or naming a schema an earlier statement already declares is refused with its
reason, and every statement is in the audit. A client sees each schema's state per database in the view
`SQL_GATEWAY.SCHEMAS`.

Status: proposed

Covers:
- `feat~write-intake~1`

Needs: scn
