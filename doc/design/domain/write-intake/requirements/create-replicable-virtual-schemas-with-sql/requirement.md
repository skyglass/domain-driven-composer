# Create Replicable Virtual Schemas with SQL

`req~create-replicable-virtual-schemas-with-sql~1`

A client declares a replicable virtual schema with SQL through the gateway, in the syntax of a materialized virtual
schema: `CREATE REPLICABLE VIRTUAL SCHEMA <schema> USING POSTGRESQL AT <connection> [, <connection> ...]`, the reference
first; a connection the gateway does not know is refused with its reason, and subscribers can be named once
`add-postgresql-database-subscriptions` registers them. The DBA creates the schema with its roles and grants on every database
before it is declared, and the gateway never creates it (ADR-173): a database that does not hold the schema is refused
with PostgreSQL's permission SQLSTATE `42501`, an error code, and a mitigation that names the DBA's step; an existing
schema is validated against the requirements of its kind before it is registered, and a schema that already holds
tables is refused until `BASED ON` can copy it. The statement declares it logged at one journal position and starts its reconciliation, so every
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
