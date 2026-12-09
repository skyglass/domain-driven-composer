# Statement Intake Glossary

The ubiquitous language of the statement intake bounded context (naming: ADR-23). Actors and shared terms are in the [global glossary](../glossary.md).

| Term | Definition |
|---|---|
| Session | One client connection through the gateway, opened with the client's own login and forwarded to the reference database. |
| Reference database | The database that decides every transaction; the others are its subscribers. |
| Pass-through | Forwarding a statement unchanged to the reference database and its answer unchanged to the client. |
| Wire protocol | The network protocol of a database, served by the gateway through the database plugin. |
| Connection pool | The bounded set of database connections of one login identity, reused between transactions. |
| Read-your-writes | The guarantee that a session's read sees its own earlier writes, kept by routing it only to a database that has applied them. |
| Event-sourcing message | A JSON document with an aggregate, its identity, the expected version, an idempotency key, and events, which the gateway translates into the dialect's SQL. |
| Published domain schema | A domain schema the gateway accepts messages for; its publication is an event of the gateway's configuration. |
| Schema configuration | How the gateway treats one schema: its mode and its reference database, a row of the configuration database until phase 3 (ADR-173). |
| Schema mode | `PASS_THROUGH`, `BUFFERED`, or `REPLICABLE`; a schema without a configuration is pass-through on the default reference. |
| Default reference | The reference database of every schema without a configuration (`ddc.gateway.default-reference`). |
| Session schema | The schema a session's unqualified names belong to: the first schema of its `search_path`. |
| Statement analysis | What the database plugin's grammar finds in a statement: its kind (`READ`, `WRITE`, `DDL`, `SESSION`, or `UNRECOGNIZED`) and the relations it names (ADR-178). |
| Route | Where a statement goes: `PASS_THROUGH` to a reference, or `BUFFER` or `REPLICATE`, which are refused until their issues add the path (ADR-177). |
| Statement router | The domain service that decides one statement's route from its analysis and the configurations of the schemas it names. |
