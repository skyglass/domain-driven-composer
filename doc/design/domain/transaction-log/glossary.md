# Transaction Log Glossary

The ubiquitous language of the transaction log bounded context ([model](model.md)). Terms of this context; the shared kernel is in the global [Glossary](../glossary.md).

| Term | Meaning |
|------|---------|
| Configuration Command | A change of the gateway's configuration committed as a metadata entry of the log: its kind, its subject, the version it expects, and concrete values, never an update mask (`CONFIGURATION_COMMAND`, a design decision, a design decision). |
| Journal event | Something the replicated journal did on an instance (a configuration command committed, leadership changed, the transaction log's state changed), published on every instance in log order; the transaction log is the cluster's event bus. |
| Configuration committed | The transaction log event of a configuration command that changed the configuration view. |
| Leadership changed | The transaction log event of an instance becoming the transaction log's leader, or stopping being it. |
| Journal state changed | The transaction log event of the transaction log's state changing on an instance. |
| Journal event sink | The port the transaction log hands its events to; an adapter outside the transaction log publishes them. |
| Journal reconciliation | How one listener of the transaction log's events brings its state in line with the transaction log: requested by an event or a safety-net timer, retried with backoff, and reported in the health indicator `journalListeners` after the last attempt. |
| Journal reconciliation health | How a listener's reconciliation stands: healthy, the failed runs since the last success, and the last error. |
| Journal reconcilers | The port that creates the reconciliation of a listener, on a thread of its own. |
| Journal listener failures | The error handler of the transaction log's listeners: told when one failed its last retry and when it recovered, so the failure is kept as a dead letter. |
| Configuration View | All Configuration Settings of a journal, as its committed configuration commands made them, in log order; part of the transaction log snapshot. |
| Configuration Setting | One setting of the configuration, identified by its kind and subject: its values, its version, and the position of the command that set it; an aggregate root that applies a command only when the command expects its current version ([`dom~configuration-setting~1`](domain/configuration_setting.md)). |
| Configuration setting key | The identity of a Configuration Setting: its kind and subject. |
| Configuration kind | What a configuration command changes: the desired or the active platform release, or a replicable virtual schema's migration phase. |
| Configuration outcome | What a committed configuration command did, with the setting after it. |
| Configuration outcome status | `APPLIED` (it expected the current version), `UNCHANGED` (it repeated the last change), or `OUTDATED` (it expected another version; nothing changed). |
| Platform Release State | The first kind of configuration: the desired and the active platform release, and each replicable virtual schema's migration phase. |
| Session Parameters | How each PostgreSQL parameter takes part in a transaction: declared (part of the settings every database shares, with its declared value), execution-only (named, never set by a client), or unknown ([`dom~session-parameters~1`](domain/session_parameters.md)). |
| Session parameter kind | How one parameter takes part: `DECLARED` (its value comes from the session parameters declaration), `OPEN_SCHEMA` (the default schema), `EXECUTION_ONLY`, `NEVER_SET` (the SQL preprocessor), `ADMINISTRATIVE` (password policies, scaling, memory limits, script languages), or `UNKNOWN`. |
| Session statement verdict | The judgment of a client's session statement on a replicable virtual schema by the session parameters declaration: the parameter, its declared value where it has one, and the verdict outcome. |
| Session statement verdict outcome | `NO_EFFECT` (it repeats a declared value), or the refusal reason `SESSION_PARAMETER_DECLARED`, `SESSION_PARAMETER_WITHOUT_EFFECT`, or `SESSION_PARAMETER_UNKNOWN`. |
| Transaction Log Entry | One committed entry of the log at a logical, gap-free, strictly increasing position; a reader stops at a corrupted one (`TRANSACTION_LOG_ENTRY`). |
| Transaction log / log | The durable, totally ordered sequence of accepted log transactions, shared by all service instances. |
| Log transaction | The statements of one submission, appended and applied atomically. Identified by a transaction ID. |
| Log entry | One whole log transaction (all its statements, stored atomically in one Raft entry), or one skip or marker, at one log position. |
| Journal | The transaction log: the Raft log of the transaction log's Raft groups on the peers' journal volumes, with the payloads of its entries in journal chunks in object storage (ADR-156). Never stored in a database. |
| Journal writer | The leader of a Raft group, which appends that group's records. With a single peer the transaction log runs on one instance; with replication, other instances forward appends to it. |
| Journal volume | A volume (for example an EBS volume, locally a host bind mount) that holds the Raft log segments of the peers on its instance; the entries' payloads are in journal chunks in object storage. |
| Raft log segment | One append-only file of the Raft log, owned by Apache Ratis. It holds only the small header of each entry (entry type, transaction ID, acceptance time); Ratis decides its format and rollover. |
| Journal chunk | One immutable object in object storage with the payloads of the entries (SQL text, typed parameters, session context) the leader gathered for up to a linger time or a size limit, compressed, then encrypted with the chunk's data key, and written once with a conditional create (ADR-156). The Raft entry holds only its key, positions, and checksum, so every client still gets its own position. It has a header, a statement dictionary, and CRC32C checksums. A position leads to its chunk and the record inside it; readers keep a bounded cache of decrypted chunks. Encryption, retention, tiering, scrubbing, and key rotation work on journal chunks. "Chunk" alone means a journal chunk. |
| Statement dictionary | The distinct SQL texts of one journal chunk, each stored once in a dictionary record before the first entry that uses it; entries refer to them by hash. |
| Master key | The key from an external secret that wraps the data key of every journal chunk. It is checked once a chunk exists, so a log without transactions starts with any key ring; at start only the latest chunk is checked, after Raft finished replaying, and readers and scrubbing find damage in older chunks. Without a valid master key the transaction log is not ready and accepts nothing. |
| Data key | The random AES-256 key of one journal chunk, stored wrapped by the master key in the chunk's header. |
| Acceptance time | The time the transaction log writer accepted an entry: the maximum of its clock and the previous entry's time, so it never goes backwards. Entries with the same time are ordered by position. |
| Marker entry | A log entry the transaction log writes itself without a payload, for example a Raft configuration entry after a restart; targets apply nothing for it, and it keeps positions gap-free. |
| Snapshot section | A named, versioned part of a state machine snapshot; unknown optional sections are kept, unknown mandatory ones make the snapshot unreadable. |
| Scrubbing | A background pass that re-reads journal chunks and verifies their checksums without keys, so a silent storage fault is found before it is needed. |
| Corrupted entry | A journal record whose checksum, authentication tag, or format does not match; reading stops at it (`CORRUPTED_ENTRY`) and the transaction log halts; a damaged or missing chunk halts it at the chunk's first position; and a torn last record is truncated on startup. |
| Retention hold | A registered claim by a subscriber, replay baseline, copy, mirror, or other journal consumer that prevents retention from deleting entries at or after its required position. |
| Schema change marker | A global log entry (also a metadata entry) with the structure a table reached after a schema change, its structure version, the release, and recorded renames; a database runs the same migration scripts at its position. |
| Structure version | The per-table number of the latest schema change; components record the version they used and refresh when a newer one appears. |
| Partition bucket | A log of the partitioned journal that holds the transactions of one hash range of partition values, with its own gap-free sequence; consolidated into the global log. |
| Consolidation | Moving committed bucket transactions into the global log in a defined order, which gives them their global positions. |
| Global entry | Any entry appended directly to the global log: a global transaction, or an entry the transaction log writes itself (schema change, settings, delegation, dead-letter, or skip entry). |
| Watermark vector | The committed sequence of every partition bucket, collected when an entry the transaction log writes itself is accepted; every bucket transaction acknowledged before that moment is at or below its bucket's watermark. |
| Watermark barrier | The rule that an entry the transaction log writes itself is placed in the global log only after a consolidated record that covers its watermark vector. |
| Partition-change entry | A versioned metadata entry for one immutable table identity that records a routing transition, its old and new routing versions, the watermark vector, and its global switch position. |
| Partition declaration | The `journal-partitioning.json` of a schema release, next to its Flyway scripts: the routing its owner declares for the schema's tables, with a `formatVersion` and a monotonically increasing `revision`. |
| Declaration revision | The number a schema owner increases with each change of its partition declaration; a lower one is refused (`PARTITIONING_REVISION_OUTDATED`), and the same one with other content (`PARTITIONING_REVISION_CONFLICT`). |
| Partition source | Where a table's routing comes from: `SCHEMA_RELEASE` for a declared table, `DERIVED_DEFAULT` for one the declaration does not name, derived from the release's object catalog. |
| Invalid declaration | A declaration the migrated structure breaks (a missing column, an incompatible type, a rule of a design decision); its table becomes `NOT_PARTITIONABLE` with reason `INVALID_DECLARATION`, and the migration still succeeds. |
| Range map | The ordered range boundaries of a `RANGE` table, part of its routing: a change of it raises the table's routing version. |
| Range boundary | The lower bound `from` of one range, in the canonical order of the bucket function; the range covers `[from, next from)`, the first is unbounded below, and its bucket is the one the bucket function gives for `from` and the bucket count in force. |
| Sensitive SQL | Producer SQL text as a redacting type: `***` in `toString()`, JSON, and exception messages; only adapters, which parse, store, or run it, call `reveal`. |
| Journal identity | The `journalId` of a journal: a random ID the leader appends once as metadata, kept across restarts and by every copy of the transaction log. |
| Position index | The runs of logical positions with their Raft indexes, assigned at apply and saved with every snapshot, through which a reader finds the Raft index of a position. |
| Identity counter | The counter of one identity column in the global log, which the leader allocates from and every peer raises with each written entry, explicit value, and starting value. |
| Statement times | The time slots of a transaction's statements and the offsets of the zones they follow, from which the applier fills every slot with the entry's acceptance time. |
| Table scope | The tables a logged transaction writes and the tables it only reads, qualified as `SCHEMA.TABLE`, recorded with its entry, so a client and an administrator see what it may change and what its result depends on; empty for an entry logged before scopes were recorded. |
| Time slot | Where a statement takes its entry's acceptance time: a bind position, or a placeholder in the text that only the gateway generates, with the zone it follows and whether it takes a timestamp or a date. |
| Zone offsets | The UTC offsets of one zone within a window around the submission, from PostgreSQL's own rules (EX-7), which an entry stores. |
| Offset change | A change of a zone's UTC offset at one instant, within the window of the zone offsets. |
| Time slot kind | Whether a time slot takes a timestamp of its precision or a date: `TIMESTAMP` or `DATE`. |
| Ambiguous side | Which repetition of a local time in the ambiguous hour of a clock change an instant is, `DST` or `ST` (EX-2). |
| Identity column use | A statement's use of an identity column: how many values to allocate, the column's maximum, and the highest explicit value it writes. |
| Identity allocation | The consecutive identity values the leader allocated to one statement, stored in the entry's header. |
| Identity allocation refusal | Why the global log refused values: `COUNTER_NOT_STARTED` or `IDENTITY_VALUES_EXHAUSTED`; the refusal is committed as metadata without a position. |
| Group commit | Writing and `fsync`ing many buffered appends together; a producer is acknowledged after the Raft group has committed its records. |
| Raft group | A set of peers that replicate one Raft log: one per partition bucket (or several buckets) and one for the global log. |
| Peer | One member of a Raft group, on one instance, with its log on that instance's volumes. |
| Leader | The peer of a Raft group that accepts appends and replicates them to the other peers; Raft elects a new one when it stops. |
| Leader-only job | Recurring journal maintenance that starts only after Ratis marks the global-log leader ready, and is cancelled when that peer loses leadership. Its timeout and failure classification decide whether it alerts or asks for a future leadership transfer. |
| Leader-job registrar | The transaction-log module API through which another bounded context registers leader-only recurring work. It is not a general-purpose scheduler. |
| Leader job | One context-owned recurring task registered with the leader-job registrar under a stable job kind and overdue limit. |
| Leader job settings | The stable job kind, run interval, and overdue limit supplied when a context registers a leader job. |
| Object storage | The port of the transaction log's bucket of objects in S3-compatible storage or a directory: create an object only if its key is free, read, list by prefix, delete, and check the bucket; no type of a storage SDK crosses it. |
| Create outcome | What a conditional create of an object tells its writer: `CREATED` when it won, `LOST_RACE` when another writer had already created the key. |
| Bucket check | The result of checking the transaction log's bucket with one call on the bucket alone: its state and what the storage answered. |
| Bucket state | Whether the transaction log's bucket can be used: `READY`, or why not: `UNREACHABLE`, `CREDENTIALS_REFUSED`, `BUCKET_MISSING`; the readiness contributor `objectStorage` names it. |
| Leader-job heartbeat | The last successful completion time of one leader job, stored as a committed metadata record keyed by its stable job kind. |
| Leader-job failure | A classified failure reported by a leader job: `DEPENDENCY` leaves leadership in place because every peer sees the outage; `LOCAL` can transfer leadership after repeated failures. |
| Leader-job failure scope | The classification carried by a leader-job failure: `DEPENDENCY` means a shared dependency failed and leadership stays in place; `LOCAL` means the peer failed locally and repeated failures may transfer leadership. |
| Leader-job registration | The closable handle returned when a leader job is registered; closing it stops the job and removes its leadership notification. |
| Replication factor | The number of peers of a Raft group: 3 by default, 5 optional, 1 for development. |
| Quorum | A majority of a group's peers (2 of 3, 3 of 5); an entry is committed when a quorum has written it. |
| Commit index | The highest Raft log index that a quorum has written; entries up to it are acknowledged and readable. |
| Log statement | One statement of a log transaction with its index and its log format: SQL text and typed parameters, or, planned, its row changes or a key set. |
| Apply mode | How a log transaction may be applied: `BATCHABLE` with neighboring transactions, or `ORDERED` alone. |
| Entry type | The kind of a log entry: `TRANSACTION`, `SKIP`, `CONFIGURATION` (a configuration command, a design decision), or `MARKER`, and, planned with a design decision, `CHECK` (a table check that each database evaluates by itself at its position, storing only counts and checksums) and `REPAIR` (rows of the reference for one subscription, which only that subscription applies). A replay applies every entry in the form it records, SQL or rows, and evaluates no row again; it evaluates a check like any database and ignores a repair for another subscription. |
| Journal state | The state of the transaction log: `STARTING`, `READY`, `MASTER_KEY_UNAVAILABLE`, `HALTED_CORRUPTED`, `RAFT_FAILED`, or `STOPPED`. |
| Journal status | The transaction log's state, its head, a corrupted position if any, and a detail text. |
| Transaction log API | `TransactionLogApi`, the module API: `append`, `appendSkip`, `read`, and `status`. |
| Skip entry | A log entry that records that an administrator skipped a log transaction. Every target and replay skips that transaction. |
| Append acknowledgement | The transaction log's confirmation that an entry is committed (`Acknowledgement`: transaction ID, position, acceptance time); write intake turns it into the producer's acknowledgement. |
| Row image | The column values of one row in a row change, with the schema version of its table: the after-image a database writes, and for an update or delete the before-image it expects. |
| Key set | The keys of the rows a set-based write with only constant values, or a delete, changes, stored instead of row images. |
| Leader Startup Step | A step of the start that only the transaction log's leader runs while every instance waits until the transaction log records it, reacting to the transaction log's events, for example a schema's initial image. |
| Startup Work | The work an instance runs on its own threads during its start, such as a step only the transaction log's leader runs; a stopping instance lets it finish or stop at a safe point, waiting up to `sgc.gateway.shutdown.work-wait`. |
