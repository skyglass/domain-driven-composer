# Transaction Log Entity Model

The entities of the transaction log bounded context ([model](model.md)); the aggregate boundaries of all contexts and the references between them are in the global [Entity Model](../entity_model_relationship.md).

## Aggregate Boundaries

```mermaid
flowchart LR
    subgraph txlog_module["txlog"]
        direction TB
        RAFT_LOG_SEGMENT["RAFT_LOG_SEGMENT<br/>Ratis Log File, Entry Headers"]
        JOURNAL_DATA_SEGMENT["JOURNAL_DATA_SEGMENT<br/>Encrypted Payload File, One Writer"]
        SEGMENT_MANIFEST["SEGMENT_MANIFEST<br/>Immutable Summary of a Closed Segment"]
        JOURNAL_DATA_SEGMENT --> SEGMENT_MANIFEST
        subgraph tx_aggregate["Aggregate Root: LOG_TRANSACTION"]
            LOG_TRANSACTION["LOG_TRANSACTION<br/>Root Entity"]
            SESSION_CONTEXT["SESSION_CONTEXT<br/>Value Object"]
            TRANSACTION_LOG_ENTRY["TRANSACTION_LOG_ENTRY<br/>Position, Encrypted SQL + Parameters"]
            LOG_TRANSACTION --> SESSION_CONTEXT
            LOG_TRANSACTION --> TRANSACTION_LOG_ENTRY
            ROW_CHANGE["ROW_CHANGE<br/>Value Object, Planned, Rows of a Statement Stored as Rows"]
            LOG_TRANSACTION --> ROW_CHANGE
        end
        PARTITION_CHANGE_ENTRY["PARTITION_CHANGE_ENTRY<br/>Committed Metadata Entity"]
        PARTITION_DECLARATION["PARTITION_DECLARATION<br/>Value Object, journal-partitioning.json of a Release"]
        PARTITION_DECLARATION --> PARTITION_CHANGE_ENTRY
        RANGE_BOUNDARY["RANGE_BOUNDARY<br/>Value Object, Lower Bound of a Range"]
        PARTITION_DECLARATION --> RANGE_BOUNDARY
    end
    RAFT_LOG_SEGMENT -. "stores headers in position order" .-> TRANSACTION_LOG_ENTRY
    JOURNAL_DATA_SEGMENT -. "stores payloads of" .-> TRANSACTION_LOG_ENTRY
    PARTITION_CHANGE_ENTRY -. "switches at" .-> TRANSACTION_LOG_ENTRY
```

## Entities

The entities of this context are journal files and records, not database rows; the transaction log writer assigns positions. Each entry is split across two files: its header in a `RAFT_LOG_SEGMENT` (owned by Ratis) and its encrypted payload in a `JOURNAL_DATA_SEGMENT` (owned by the transaction log's state machine), which gets a `SEGMENT_MANIFEST` when it closes.

```mermaid
erDiagram
    LOG_TRANSACTION ||--|{ TRANSACTION_LOG_ENTRY : "contains"
    RAFT_LOG_SEGMENT ||--|{ TRANSACTION_LOG_ENTRY : "holds header of"
    JOURNAL_DATA_SEGMENT ||--|{ TRANSACTION_LOG_ENTRY : "holds payload of"
    JOURNAL_DATA_SEGMENT ||--o| SEGMENT_MANIFEST : "is summarized by"
    LOG_TRANSACTION ||--o| TRANSACTION_LOG_ENTRY : "is skipped by"
    TRANSACTION_LOG_ENTRY ||--o| PARTITION_CHANGE_ENTRY : "records switch for"
    PARTITION_DECLARATION ||--o{ PARTITION_CHANGE_ENTRY : "is the source of"
    PARTITION_DECLARATION ||--o{ RANGE_BOUNDARY : "maps a RANGE table by"
    LOG_TRANSACTION ||--o{ ROW_CHANGE : "stores rows of a ROW statement as"

    LOG_TRANSACTION {
        varchar transaction_id PK
        bigint position UK
        varchar producer
        varchar apply_mode
        varchar dialect
        json session_context
        varchar traceparent
        json identity_uses
        json identity_allocations
        json statement_times
        timestamp acceptance_time
        json table_scope
    }
    TRANSACTION_LOG_ENTRY {
        bigint position PK
        varchar type
        varchar transaction_id FK
        timestamp acceptance_time
        int format_version
        binary encrypted_payload
        varchar skipped_transaction_id FK
        varchar configuration_command
    }
    PARTITION_CHANGE_ENTRY {
        varchar transition_id PK
        varchar table_id
        bigint old_routing_version
        bigint new_routing_version
        bigint switch_position UK
        int format_version
        varchar source
        bigint declaration_revision
    }
    PARTITION_DECLARATION {
        varchar schema_name PK
        bigint revision PK
        int format_version
        varchar digest
        varchar release
        json tables
    }
    RANGE_BOUNDARY {
        varchar table_name PK
        varchar lower_bound PK
        bigint routing_version
        int assigned_bucket
    }
    RAFT_LOG_SEGMENT {
        bigint first_index PK
        bigint last_index
    }
    JOURNAL_DATA_SEGMENT {
        bigint first_position PK
        int format_version
        varchar master_key_id
        binary wrapped_data_key
        timestamp created_at
    }
    SEGMENT_MANIFEST {
        varchar segment PK
        bigint first_position
        bigint last_position
        bigint first_acceptance_micros
        bigint last_acceptance_micros
        int record_count
        int format_version
        varchar master_key_id
        bigint size_bytes
        int checksum
    }
```

### LOG_TRANSACTION

The statements of one submission; stored as the payload of exactly one
`TRANSACTION` entry (`LogTransaction` in `TransactionLogApi`).

| Attribute | Description | Data Type | Validation Rules |
|-----------|-------------|-----------|------------------|
| transaction_id | Transaction identity, returned to the producer | String | Required, not blank; the ID of its entry |
| position | Position of its entry | Long | Assigned by the transaction log writer at commit |
| producer | Submitting producer | String | From the token |
| apply_mode | Classifier result | Enum (`BATCHABLE`, `ORDERED`) | Required |
| dialect | SQL dialect | String | `POSTGRESQL` |
| session_context | Declared session values (shared kernel), identified by the declaration version | Value object | Stored with the transaction as the declaration version, set again by apply |
| traceparent | W3C trace context of the submitting request | String / null | Optional |
| statements | Statements with SQL text and typed parameters | List | 1..n; statement indexes consecutive from 1 |
| identity_uses | Identity columns its statements leave to the global log or write explicitly | List | Count is rows times sets of bound parameters |
| identity_allocations | Identity values the leader allocated, stored in the entry's header | List | Empty until allocated; consecutive per statement |
| statement_times | The time slots of its statements and the offsets of their zones | Object | Empty without clock functions; every slot's zone has offsets |
| acceptance_time | The acceptance time the leader gave its entry, which the apply side adds from the log entry | Timestamp | Empty in a transaction as appended |
| table_scope | The tables it writes and the tables it only reads, qualified as `SCHEMA.TABLE` | Object | Empty for an entry logged before scopes were recorded |

### TRANSACTION_LOG_ENTRY

One entry at one log position (`LogEntry`): its header is in the Raft log
segment, its payload in a journal data segment.

| Attribute | Description | Data Type | Validation Rules |
|-----------|-------------|-----------|------------------|
| position | Logical log position | Long | Gap-free, strictly increasing, commit order; not a Raft index |
| type | Kind of entry | Enum (`TRANSACTION`, `SKIP`, `CONFIGURATION`, `MARKER`) | `MARKER` for schema change markers; `CONFIGURATION` for a configuration command, which no target applies; Raft-internal entries and metadata are never read |
| transaction_id | ID of the transaction, skip, or configuration entry | String / null | Null for `MARKER` |
| acceptance_time | Monotonic acceptance time | Timestamp / null | Never earlier than the previous entry's; null for `MARKER` |
| format_version | Record format | Integer | Readers reject unknown versions |
| transaction | The decoded transaction of a `TRANSACTION` entry, for readers | Log transaction / null | Decrypted from the payload when read |
| encrypted_payload | Transaction or skip content | LZ4/zstd-compressed, then AES-256-GCM ciphertext in a journal data segment | Position, transaction ID, and acceptance time are associated data; SQL text is stored once per segment in its statement dictionary; never logged or shown |
| skipped_transaction_id | Transaction a skip refers to | String / null | For `SKIP` |
| configuration_command | The configuration command of a `CONFIGURATION` entry, for readers | Configuration command / null | For `CONFIGURATION`; decrypted from the payload when read |

### JOURNAL_DATA_SEGMENT

| Attribute | Description | Data Type | Validation Rules |
|-----------|-------------|-----------|------------------|
| first_position | First position the segment holds; also its file name | Long | Positive |
| format_version | Segment format | Integer | Readers reject unknown versions and unknown mandatory flags |
| master_key_id | Master key that wraps the data key | String | Must match the configured master key |
| wrapped_data_key | The segment's AES-256 data key, wrapped | Bytes | Unwrapped only with the master key |
| created_at | Creation time | Timestamp | The segment closes at `journal.segment.max-age` or `max-size` |

### SEGMENT_MANIFEST

| Attribute | Description | Data Type | Validation Rules |
|-----------|-------------|-----------|------------------|
| segment | Segment file name | String | Written once when the segment closes |
| first_position, last_position | Positions in the segment | Long | `first ≤ last` |
| first_acceptance_micros, last_acceptance_micros | Acceptance times in microseconds | Long | Monotonic |
| time_index | Sparse acceptance times of the entries between them | Map | One sample per stride |
| format_version | Manifest format | Integer | Readers reject unknown required keys |
| master_key_id | Master key of the segment | String | Checked without reading the segment |
| size_bytes | Size of the segment file | Long | Matches the segment |
| record_count | Entry records | Integer | Matches the segment |
| checksum | CRC32C of the segment file | Integer | Verified by scrubbing without keys |
