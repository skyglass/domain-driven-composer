# Transaction Log Context Model

Bounded context of the `txlog` module. It has no use case of its own: it
stores the log for the other contexts. Status: implemented as a
single-peer journal (`add-durable-transaction-log-store`, an earlier issue);
replication, partition buckets, and consolidation follow. See the
[Context Map](../context_map.md) for its relationships.

## Purpose and Module API

Keeps the durable, totally ordered transaction log: appends whole log
transactions atomically, acknowledges them after commit, and serves
committed entries from a position. It never executes SQL.

* `TransactionLogApi` (module API, published language): `append`,
  `appendSkip`, `appendConfiguration`, `configuration`, `read(fromPosition, maxEntries)`, `status`; the value types
  `LogTransaction`, `LogStatement`, `TypedParameter`, `SessionContext`,
  `LogEntry`, `EntryType`, `Acknowledgement`, `JournalStatus`, `ConfigurationCommand`, `ConfigurationSetting`,
  `ConfigurationOutcome`.
* Readiness: the health indicator `journal`.

## Aggregates, Entities, and Value Objects

* **LOG_TRANSACTION** (aggregate root): the statements of one submission,
  appended and applied atomically, identified by its transaction ID.
* **TRANSACTION_LOG_ENTRY** (entity): one log entry at one position, a
  transaction, a skip, a configuration command, or a marker.
* **CONFIGURATION_SETTING** (aggregate root, identity: kind and subject, `ConfigurationSettingKey`): one setting as the
  committed configuration commands made it, in log order; it applies a command only when the command expects its
  current version (0 while nobody set it), treats a repeat of the last change as a no-op, and refuses any other
  ([`dom~configuration-setting~1`](domain/configuration_setting.md), a design decision). The transaction log keeps all settings as its
  **configuration view**, part of its snapshot.
* **CONFIGURATION_COMMAND** (value object): a change with its kind, subject, expected version, and concrete values; the
  first kind is the platform release state. Its values are no secrets, nor are a setting's.
  Other contexts keep their own read models of the view (access: the configuration read model); the log never writes one.
* **PARTITION_CHANGE_ENTRY** (entity): a committed metadata entry that
  changes one table's routing at its recorded global switch position.
* **PARTITION_DECLARATION** (value object): the `journal-partitioning.json`
  of one schema release, with its `formatVersion`, `revision`, digest, and the
  declared routing per table; a committed partition change records
  the declaration it came from.
* **Session context**, **session parameters declaration** (`dom~session-parameters-declaration~1`), **typed parameter**,
  **statement** (value objects).
* **ROW_CHANGE**, **Row image**, **Key set**, and **Log format** (value objects, planned, a design decision): a statement stored as
  the rows the reference changed, instead of canonical SQL.
* **Journal** (aggregate of the storage): the Raft log with its
  **Raft log segments** (entry headers, each with the key of its chunk) and the
  **journal chunks** (encrypted payloads, immutable objects in object storage,
  ADR-156); **snapshots** of versioned sections.
* **Master key** and **data key** (value objects; keys never leave the
  context).
* **Leader-only job runner** (adapter): starts journal maintenance from Ratis'
  leader-ready callback and cancels it when that leadership ends.
* **Leader-job registrar** (module API): lets a bounded context register its
  recurring work with that runner; it does not expose a general scheduler.
* **Leader job failure scope** (value): `DEPENDENCY` for a shared outage or
  `LOCAL` for a peer-local failure that may justify leadership transfer.

## Invariants

* Positions are logical, gap-free, and strictly increasing, assigned by the
  state machine in commit order to every transaction and skip; Raft indexes,
  Raft-internal entries, and metadata (leader-job heartbeats, the transaction log
  identity) stay inside the transaction log adapter and take no position. A position
  index of runs maps them to Raft indexes and is saved with every snapshot; a
  snapshot without it, of record format 1, is ignored, so the whole Raft log is
  replayed and numbered once. The transaction log has one `journalId`, appended once by
  the leader (a design decision, `req~durable-ordered-transaction-log~2`).
* A log transaction is one entry: after a crash all its statements are in
  the log or none.
* An append is acknowledged only after its entry is committed, which with
  one peer means its payload and header are written and `fsync`ed.
* Readers see committed entries only, and stop at a corrupted record: no
  entry at or after it is served.
* SQL text and parameters are stored only compressed and encrypted under
  the chunk's data key and appear in no message, log, or status
  (`req~protect-log-data-at-rest~1`).
* Acceptance times never go backwards; positions, not times, order
  entries.
* Only retention deletes chunks; snapshots never purge the log.
* A damaged or missing chunk halts the log at the chunk's first position; no entry at or after it is served.
* Statement times come from the log: a transaction stores its statements' time slots, each a bind position or
  a placeholder only the gateway generates, and the offsets of the zones they follow within a window around the
  submission. The applier fills every slot from the entry's acceptance time and these offsets alone, so every
  database, replay, and restart gets the same value, and derives the side of a time in the ambiguous hour of a clock
  change (EX-2). The leader refuses an entry whose acceptance time lies outside a stored window, as a refusal without
  a position, before it allocates identity values.
* Identity values come from the global log: the leader allocates them when it starts an entry and writes them
  into the entry's header, and every peer folds the values of each written and applied entry, explicit values, and
  starting values into its counters, so no value is given twice. `TransactionLogApi.hasIdentityCounter` tells whether a
  counter exists, and `TransactionLogApi.startIdentityCounter` appends its starting value as metadata. A refused
  allocation is committed as metadata without a position, so the client stays usable.
* A partition-change entry is encoded with a format version and immutable
  table identity, old and new routing versions, source, reason, selected
  columns or non-partitionable reason, watermark vector, and switch
  position. Readers reject an unknown mandatory record version.
* A schema's partition declaration comes only from its owner's release: its `revision` only increases, the same `revision` never has
  other content, and an identical declaration commits nothing. Its digest is
  not part of the release a client sends.
* A table the declaration does not name is routed by its derived default
  (source `DERIVED_DEFAULT`); a declaration that the migrated structure breaks
  routes its table globally (`INVALID_DECLARATION`), and never fails the
  migration. A table declared `partitionable: false` is `NOT_PARTITIONABLE`
  with reason `DECLARED_NOT_PARTITIONABLE`.
* A statically invalid declaration refuses the whole upload with reason
  `INVALID_PARTITION_DECLARATION` and a JSON Pointer to the entry, before any
  drain. Uploads of one schema are serialized: one during an unfinished
  partition change answers `503 PARTITION_CHANGE_IN_PROGRESS`.
* A `RANGE` table has exactly one column; its ranges cover `[from, next from)`,
  the first is unbounded below, and a `NULL` value goes to the global log. Each
  range gets the bucket the bucket function gives for its lower bound and the
  bucket count in force; the declaration names no bucket. A change of its range
  map raises its routing version; no other version exists.
* `LOW_CARDINALITY` is measured on the reference after the release, carries
  counts and the threshold only, never blocks, and is silenced by the table's
  `acknowledgedWarnings`.

For example, schema `SALES` routes `ORDERS` by `CUSTOMER_ID` and accepts the
`LOW_CARDINALITY` of `IS_ACTIVE` for `SUBSCRIPTIONS` in its
`db/migration/sales/journal-partitioning.json` (the format is
`doc/api/journal-partitioning.schema.json`):

```json
{
  "formatVersion": 1,
  "revision": 2,
  "tables": {
    "ORDERS": { "method": "HASH", "columns": ["CUSTOMER_ID"], "reason": "orders are written per customer" },
    "SUBSCRIPTIONS": { "method": "HASH", "columns": ["IS_ACTIVE"], "acknowledgedWarnings": ["LOW_CARDINALITY"],
                       "reason": "two writers, one per state" }
  }
}
```

### Routing after a schema change

* **Marker contents:** a `SCHEMA_CHANGE` marker carries, per affected
  table, its immutable table identity, the new structure version, and the
  table and column renames its scripts recorded. The markers and the release's
  `PARTITION_CHANGE_ENTRY` are one log transaction, so a leader that
  fails around their commit leaves the old release with the old routing, or the
  new release with the new routing.
* **Table identity:** a rename keeps the identity, and routing follows it; a
  drop ends it (`TABLE_DROPPED`), and a table created again gets a new one with
  nothing carried over. A declaration entry under the new table's name applies
  to it.
* **Changes outside the service:** found by the check of the stored columns on
  the next transaction (`resolve-the-partition-of-a-transaction`); its position
  is that transaction's, not the change's, so writes in between keep the old
  routing until the switch, and the barrier consolidates them first.
* **Rules after a schema event:** a design decision rules 2 and 3 are evaluated again for
  every affected table. A derived default is derived again only when its column
  is gone or retyped; after an unrelated key change it stays, and the schema
  owner is flagged.

| Reason | Kind | Status, retry | What the schema owner or operator does |
|---|---|---|---|
| `INVALID_PARTITION_DECLARATION` | upload refused | `422`, no | fix the entry the JSON Pointer names, and deploy again |
| `PARTITIONING_REVISION_OUTDATED` | upload refused | `409`, no | deploy the owner's latest version; an old instance is being replaced |
| `PARTITIONING_REVISION_CONFLICT` | upload refused | `409`, no | raise the `revision` of the changed declaration |
| `PARTITION_CHANGE_IN_PROGRESS` | upload refused | `503`, yes (`Retry-After`) | nothing; the Java client waits |
| `INVALID_DECLARATION` | table `NOT_PARTITIONABLE`, alert | — | fix the declaration in a new release |
| `DECLARED_TABLE_MISSING` | warning | — | remove or rename the entry before the next release, which refuses it |
| `DECLARED_COLUMN_RENAMED` | warning | — | rename the column in the declaration before the next release, which refuses it |
| `REDERIVED_AFTER_SCHEMA_CHANGE` | table state | — | none; declare the columns to choose others |
| `KEY_OUTSIDE_PARTITION` | table with derived columns `NOT_PARTITIONABLE` | — | declare the partition columns; a declaration overrides the rule |
| `FOREIGN_KEY_WITHOUT_MAPPING` | table `NOT_PARTITIONABLE` | — | declare a co-partition mapping |
| `TABLE_DROPPED` | routing removed | — | none |
| `HOT_RANGE` | upload warning | — | acknowledge it in the declaration, or prefer `HASH` for an always-increasing column |

The four upload reasons become rows of the user guide's error catalog when
`own-schemas-and-run-their-flyway-migrations` and
`manage-journal-partition-columns-across-subscribed-databases` answer them,
because the catalog lists exactly the reasons the code answers; the
others become entries of the operator runbook there.

### Range routing

* A key goes to the range `[from, next from)` that contains it, in the
  canonical order of the bucket function (KR1); a key below the first bound to
  the first range, and a `NULL` value to the global log. A predicate whose keys
  can span two ranges goes to the global log as a whole.
* Each range's bucket is the bucket function of its lower bound under the
  bucket count in force, so a split moves only its new part, a merge only the
  merged part, and doubling the bucket count reassigns ranges like hashed keys.
* **Metrics and audit:** each partition change records the old and new range
  maps with their routing versions and the moved ranges; metrics count writes
  per range, writes routed globally because a predicate spans ranges, and
  refusals of a stale routing version.

### Read-only routing resources

Partition columns change only by a schema release; the admin REST API reads
them, and `manage-journal-partition-columns-across-subscribed-databases`
adds these resources to `doc/api/openapi-v1.json` when it implements them:

* `GET /api/v1/admin/tables/{schema}.{table}/partition-columns`: the declared or
  derived columns, `method`, `source` (`SCHEMA_RELEASE` or `DERIVED_DEFAULT`),
  `revision`, release, warnings with counts only, and the state of a transition.
* `GET /api/v1/admin/tables/{schema}.{table}/partition-columns/history`: the
  partition changes with their release and `revision`, paged.
* The schema owner's upload takes `validateOnly: true`, which runs the static
  checks and stores nothing. No method changes routing.

### Statements and rows in one transaction

Each statement of a log transaction records its log format. In a transaction over several tables, statements
stored as canonical SQL and statements stored as rows keep their order, as one atomic entry under one row limit:

* a statement in the format `STATEMENT` runs on each database as canonical SQL;
* a statement in the format `ROW` applies its row changes, or its key set, as stored, and no database evaluates the
  statement again, a replay included;
* the whole transaction commits on a database with its applied position, or not at all;
* a table without an enabled primary key takes no row change, so a write to it is always canonical SQL, and a write
  to it that could only be stored as rows is refused with `ROWS_NOT_NAMED`;
* row values are as confidential as SQL text and parameters: encrypted at rest, never in a log line or an answer.


Business rules of the domain classes, each specified by its dom item:

* positions are gap-free, increasing, and committed, and readers stop at a corrupted entry (enforced by the transaction log adapter and proven by the tests of a design decision and a design decision);
* a log transaction is whole, and its statements are numbered from 1 (`dom~log-transaction~1`);
* statement times come from the acceptance time of the entry (`dom~log-transaction~1`);
* identity values come from the allocation of the global log (`dom~log-transaction~1`);
* a partition declaration is valid as a whole before any of it takes effect (`dom~partition-declaration~1`);
* the same session values reach every database (`dom~session-context~1`, `req~same-session-values-everywhere~2`).
* each session parameter is part of the settings, settable by a session, both, or neither (`dom~session-parameters~1`);
* zone offsets give the local time of an instant and the side of a repeated hour (`dom~zone-offsets~1`).

## Lifecycle

* Journal state: `STARTING` → `READY`; `STARTING` →
  `MASTER_KEY_UNAVAILABLE` (no valid master key, nothing accepted or
  served); `READY` → `HALTED_CORRUPTED` (a reader or scrubbing found a
  corrupted record, or a damaged or missing chunk); `READY` → `RAFT_FAILED` (the Raft server hit a fatal
  error; nothing is accepted or served until a restart, and the instance keeps
  running, a design decision); any → `STOPPED`.
* Journal chunk: gathered by the leader (until a linger time or a size limit) → written once with a
  conditional create → referenced by a committed Raft entry (immutable, readable) → deleted by retention (later
  issue). A chunk whose Raft entry never committed is an orphan, which retention removes.
* Start: `STARTING` checks the master key against the latest chunk only after Raft finished replaying; a log
  without chunks starts with any key ring.
* Log entry: accepted (header stamped by the transaction log writer) → written →
  committed (acknowledged, readable).

## Domain Events

* Published: none. The transaction log entry is itself the fact, and an append never touches
  the configuration database (a design decision, `req~durable-ordered-transaction-log~2`).
* Consumed: none.

## Commands

None: it has no use case of its own; write intake appends through its module API.

## Policies

None: this context emits the transaction log events (`SpringJournalEventPublisher`, a design decision) and reacts to none of them; the
reactions are in the contexts that own their use cases ([event API](../../event_api.md)).

## Partition-Change Cases

Every way a table's partition columns can change at runtime, with its expected outcome, across the specifications of
an earlier issue (the transition contract), an earlier issue (declared partition columns, cases 1 to 6 and 21), an earlier issue (DDL and failover,
cases 7 to 20, 22, and 23), and an earlier issue (range transitions, cases 24 to 28). It comes from the retired delivery index
`specify-scenarios-for-changing-partition-columns-at-runtime`.

| # | Change | Trigger | Expected outcome |
|---|---|---|---|
| 1 | A release declares partition columns for a table that used its default | `journal-partitioning.json` in the schema release | checked against the migrated reference; barrier (the migration's hold, or a design decision for a file-only release); after the switch position, routing by the declared columns; source `SCHEMA_RELEASE` |
| 2 | A release declares other columns for a declared table | release file | as 1; transactions accepted during the barrier go to the global log |
| 3 | A release removes a table's declaration | release file | the default is derived from the release's object catalog (first column of the primary key, else `NOT_PARTITIONABLE`) and stored with source `DERIVED_DEFAULT`; barrier; routing by the default |
| 4 | A release declares a table `partitionable: false` | release file | from the switch position, every transaction on it goes to the global log (`DECLARED_NOT_PARTITIONABLE`); no barrier needed beyond the switch entry |
| 5 | A release makes a `NOT_PARTITIONABLE` table partitionable again | release file | checked (rules of a design decision); barrier; then routing by its columns |
| 6 | A declaration that breaks a rule | release file | a static error (JSON Schema, other schema, range boundaries, `revision`) refuses the upload and changes nothing; an error against the migrated structure (missing column, incompatible type, foreign key without mapping; a primary key outside the declared columns is no error, because a declaration overrides rule 2) makes the table `NOT_PARTITIONABLE` (`INVALID_DECLARATION`) with an alert, and the migration succeeds |
| 7 | A stored column is dropped by a migration | `SCHEMA_CHANGE` marker | at the marker's position the columns are re-derived (`REDERIVED_AFTER_SCHEMA_CHANGE`); transactions between the DDL and the switch go to the global log |
| 8 | A stored column's type changes by a migration | `SCHEMA_CHANGE` marker | as 7 |
| 9 | A stored column is renamed by a migration | marker with a recorded rename | the stored column name follows the rename at the marker's position; values and hashes are unchanged, so routing does not change and no barrier is needed; a declared column follows the rename too, and the old name in the declaration warns `DECLARED_COLUMN_RENAMED` and is refused by the next upload |
| 10 | A stored column is dropped, retyped, or renamed outside the service | the check of the stored columns on the next transaction (`resolve-the-partition-of-a-transaction`) | treated as drop (7); transactions on the table go to the global log until the switch; a declared table routes globally (`INVALID_DECLARATION`) instead of being re-derived |
| 11 | The primary key changes so that the stored default is no longer its first column | DDL | the stored default stays (it is not re-derived while its columns exist); the table is flagged for the administrator |
| 12 | The primary key changes so that it no longer contains the stored derived default (rule 2) | DDL | at the marker's position the table becomes `NOT_PARTITIONABLE` (`KEY_OUTSIDE_PARTITION`); a declared table keeps its routing |
| 13 | A foreign key is added to a partitioned table without a co-partition mapping (rule 3) | DDL | at the marker's position the table becomes `NOT_PARTITIONABLE` (`FOREIGN_KEY_WITHOUT_MAPPING`) |
| 14 | That foreign key is removed, or a co-partition mapping is added | migration or release file | the table becomes partitionable again with a barrier |
| 15 | A co-partition mapping is removed while multi-table transactions on both tables are pending | release file | barrier on both tables; their transactions go to the global log until the switch |
| 16 | The table is dropped | DDL | its stored columns are removed at the marker's position (`TABLE_DROPPED`); later statements on it are delegated or fail in PostgreSQL as for any unknown table; an entry under its name in the declaration warns `DECLARED_TABLE_MISSING` and is refused by the next upload |
| 17 | The table is dropped and created again with the same name | DDL | the stored columns are derived again from the new table (no carry-over); barrier; a declaration entry under its name applies to the new table |
| 18 | The table is renamed by a migration | marker with a recorded rename | the stored columns move to the new name; routing does not change; a declaration entry under the old name warns `DECLARED_TABLE_MISSING` and is refused by the next upload |
| 19 | A change arrives while transactions of the table are in buckets and not yet consolidated | any of the above | the barrier consolidates them first; no transaction accepted before the change is applied after one accepted after it |
| 20 | A retry of a transaction whose original went to bucket A arrives after a change routes it to bucket B | retry | the original acknowledgement is returned; nothing is appended |
| 21 | Two owner instances upload different declarations | release file | uploads are serialized per schema; a lower `revision` is refused (`PARTITIONING_REVISION_OUTDATED`), the same `revision` with other content is refused (`PARTITIONING_REVISION_CONFLICT`), and an upload during an unfinished transition gets `503 PARTITION_CHANGE_IN_PROGRESS`; both attempts are audited |
| 22 | The leader fails during the barrier | failover | the new leader finishes the barrier from the transaction log; no transaction is lost or reordered |
| 23 | A subscriber is paused or behind during the change | subscriptions | nothing to do: subscribers apply the global log in order, and routing only affects intake |
| 24 | A range of a `RANGE` table is split, and its new part gets the bucket of its lower bound | release file | barrier on the table; after the switch position, keys in the new part go to its bucket; nothing is reordered |
| 25 | Two ranges are merged into one | release file | as 24 |
| 26 | A table is switched from `HASH` to `RANGE` or back | release file | as 24, for the whole table; the upload reports `HOT_RANGE` unless the file acknowledges it |
| 27 | A statement's range predicate spans a boundary that is being moved | routing | it goes to the global log, as any predicate spanning ranges |
| 28 | An instance routes with a routing table older than a completed range change (KR3) | routing | the bucket leader rejects the transaction internally; the instance refreshes its routing table and routes it again; the producer sees only the normal acknowledgement |

## Code Mapping

`DomainModelSynchronizationArchitectureTest` compares this table with the code (ADR-18). The backlog issue that implements an element adds its row.

| Model element | Java type | Status | Attributes outside the type |
|---------------|-----------|--------|-----------------------------|

## Specifications and Requirements

* Requirements and the scenarios that prove them: [feature](feature.md) (`feat~transaction-log~1`).
* Its planned schema-migration use cases, `partition-column-declarer` among
  them, are in [Use Cases](use_cases.md); its implemented requirements are
  proven by scenarios of `durable-log-appender` filed under them, and by unit and integration tests of
  `dsn~append-only-file-journal~3`, `dsn~group-commit-fsync~2`, and `dsn~embedded-multi-raft-journal~1`.

## Glossary, Entity Model, and Use Cases

* [Glossary](glossary.md): the ubiquitous language of this context.
* [Entity Model](entity_model_relationship.md): its ER diagram and entity
  attributes.
* [Use Cases](use_cases.md): its use cases with their EventStorming
  diagrams and specifications.
