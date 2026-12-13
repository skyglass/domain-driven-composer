# GH-49 Keep Objects in S3-Compatible Storage Behind One Port

**Milestone:** OS-1

## Goal

Give every later issue one way to keep files in S3-compatible object storage, before the first write log needs it: the transaction
logs of replicable virtual schemas (`probe-transaction-logs-in-object-storage` and its slices) and, after OS-1, the
Iceberg tiers (`keep-the-transaction-log-in-iceberg-format`, `keep-each-aggregates-event-history-in-s3-compatible-object-storage`) build on it instead of each
bringing its own (ADR-155, maintainer, 2026-12-09: "we already discussed S3-compatible storage, SeaweedFS locally and S3
on AWS").

## Design

* **The storage port of ADR-155**, in its own Maven module `ddc-object-storage` (package `io.github.skyglass.ddc.storage`,
  error prefix `OBJ`), so that the gateway and, after OS-1, a client application's event history
  (`keep-each-aggregates-event-history-in-s3-compatible-object-storage`) use the same port (maintainer, 2026-12-12:
  "confirm a"): write an object with a conditional create (`If-None-Match: *`), read, list by prefix, and delete; a
  lost conditional create is a typed outcome, not an exception, because callers use it for optimistic concurrency.
  The module knows no secret store: it takes the two credentials as suppliers, which the gateway backs with secret
  references, read at the moment of each request.
* **Only `412 Precondition Failed` is a lost race** (G3, maintainer, 2026-12-12): Amazon S3's
  `409 ConditionalRequestConflict`, sent when a conflicting operation such as a delete finished during the upload, is
  retried after a pause that grows with each attempt, and one that persists makes the store unavailable, never a lost
  race. A missing bucket (`404`) and refused credentials (`403`) are refusals with an error code of `ddc-errors` and a
  mitigation (G4).
* **A listing counts the keys it returns** and follows the continuation token: SeaweedFS's `ListObjectsV2` has no
  `KeyCount` (G4).
* **Two implementations:** the filesystem, for unit and integration tests without a container (the conditional create
  by an atomic create-if-absent), and S3, through the AWS SDK, for SeaweedFS and Amazon S3.
* **SeaweedFS pinned by digest** in the fixture and in Compose, so that a new image that breaks the conditional create
  fails the contract test instead of a run (G4).
* **The fixtures:** `SeaweedFsFixture` in `ddc-test-support`, one shared container per build like `SharedTestDatabase`
  (ADR-35), with a bucket per test class; SeaweedFS in the local Compose environment.
* **One contract test** with the same cases against the filesystem, SeaweedFS, and, in the AWS run, Amazon S3: the
  conditional create, a lost race between two writers, read after write, listing in key order, and delete.
* **Configuration:** `ddc.gateway.object-storage.endpoint`, `bucket`, `region`, `access-key-id`, and
  `secret-access-key`, the last two as secret references; the gateway creates the store only when an endpoint is set.
  The AWS SDK's `s3` client runs on the JDK's URL-connection HTTP client, without the Apache and Netty clients, as in
  the reference project. The bucket, the endpoint, the region, and the credentials are settings, the credentials as secret
  references (`rotate-secrets-and-keys-without-a-restart`), never on a command line; no telemetry of the store
  (`constr~no-internal-telemetry~1`). The adapter sends no encryption header: Amazon S3 encrypts every new object by
  default, and SeaweedFS holds only test and demo data (G2).
* **Health:** the store's reachability becomes part of readiness with its first user,
  `probe-transaction-logs-in-object-storage`, not in this issue, where no feature uses it yet
  (`define-degraded-operation-when-a-dependency-is-unavailable`, G1).
* **Contract of the port** (`contract-derived-before-code`):
  * *Precondition:* a bucket that exists, and credentials that may use it.
  * *Postconditions:* `create` returns `CREATED` when this writer stored its bytes, and `LOST_RACE` when the key held an
    object already, whose bytes stay unchanged; `read` returns the bytes last created at the key, or nothing; `list`
    returns every key under the prefix in ascending order, across pages; `delete` leaves no object at the key, also
    when there was none.
  * *Invariants:* an object, once created, never changes (no overwrite); of writers racing for one key exactly one
    gets `CREATED`.
  * *Refusals:* a missing bucket (`404`), refused credentials (`403`), and a store that does not answer within its
    timeouts are `ObjectStorageUnavailableException`s with an `E-OBJ` code and a mitigation; Amazon S3's
    `409 ConditionalRequestConflict` is retried with a pause that grows, and one that persists is the same exception,
    never `LOST_RACE`.
  * *Interruption:* a `create` whose answer is lost may have stored the object: the caller reads the key to learn
    whether its own bytes are there before it writes elsewhere; a retried `create` of the same bytes answers
    `LOST_RACE`, which the caller tells apart by reading. `delete` and `read` are safe to repeat.
* **How fast the port appends (maintainer, 2026-12-13: "add the SeaweedFS measurement"):**
  `ObjectStorageAppendBenchmarkIT` (tag `Benchmark`, on demand) measured Kafka-style batches of events on SeaweedFS
  against single-row commits on PostgreSQL (`doc/experiments/object-storage-appends.md`); it led to ADR-204.
* **Security:** touches `affects_authentication_authorization.md` (the store's credentials),
  `data_at_rest_pii_and_local_persistence.md` (objects at rest, encrypted by Amazon S3 by default),
  `affects_infrastructure_or_configuration.md` (SeaweedFS in Compose, the settings), and
  `involves_new_dependencies_or_services.md` (the AWS SDK, SeaweedFS);
  new threat: a bucket readable or writable by others than the gateway, mitigated by ADR-155's credentials per
  deployment and a bucket policy that grants only the gateway; objects at rest are encrypted by Amazon S3's default
  encryption.

## Dependencies

* none: it comes right after the driver slices in `PLAN.md`, so that `probe-transaction-logs-in-object-storage` tests
  the transaction log on SeaweedFS early (maintainer, 2026-12-11); the write log of
  `buffer-asynchronous-writes-of-a-schema-in-the-gateway` (ADR-149) uses it later.

## Demo Slice (Rewind Bank)

The Compose environment starts SeaweedFS beside PostgreSQL and Keycloak, and the contract test passes against it.

## Acceptance Criteria

* The contract test passes on the filesystem and on SeaweedFS, and its AWS run is documented with its command.
* Two writers racing for one object key: exactly one wins, the other gets the lost outcome, and nothing is overwritten.
* Amazon S3's `409 ConditionalRequestConflict` is retried and, when it persists, reported as unavailable, never as a
  lost race; a missing bucket and refused credentials are refusals with an error code and a mitigation.
* A listing returns every key under its prefix in key order without relying on `KeyCount`.
* The credentials come only from secret references.
* The demo slice works at its test level.

## Tasks

- [x] Write the port, its two implementations, `SeaweedFsFixture`, and the contract test.
- [x] Wire the store into the gateway with `ddc.gateway.object-storage.*`, and document the settings in the user guide.
- [x] Add SeaweedFS, pinned by digest, to the Compose environment (`config/seaweedfs/compose.yml`).
- [x] Add the threat to the security assessment with its decision (`thrt~others-than-the-gateway-use-its-bucket~1`, T14).
- [x] Promote ADR-155 to `draft` with its evidence.
- [x] Run the product discovery review before committing a visible change.
- [x] Run `scripts/local-ci.sh --affected`, and Sonar in the final pre-merge check; record the acceptance evidence
      (2026-12-13: the scoped check passed; Sonar 0 issues and 0 hotspots after fixing 5, unit coverage 95.3%).

## Acceptance Evidence

| Acceptance criterion | Evidence | Status |
|---|---|---|
| The contract test passes on the filesystem and on SeaweedFS, and its AWS run is documented with its command | `ObjectStorageContractTest` (7 cases) in `FileSystemObjectStorageTest` and `S3ObjectStorageContractIT` on SeaweedFS 4.57, green on 2026-12-13; `AmazonS3ObjectStorageContractIT` with its command in the developer guide, "Object storage" | Verified |
| Two writers racing for one object key: exactly one wins, the other gets the lost outcome, and nothing is overwritten | `ofTwoConcurrentWritersExactlyOneWinsAndTheOtherLearnsThatItLost` (10 races) and `aSecondCreateOfAKeyLosesAndKeepsTheFirstBytes`, on the filesystem and SeaweedFS | Verified |
| `409` retried and, when it persists, unavailable, never a lost race; a missing bucket and refused credentials are refusals with an error code and a mitigation | `S3ObjectStorageAnswersTest`: `retriesAConflictAndCreatesTheObject`, `retriesAConflictAndThenLosesTheRace`, `reportsAConflictThatPersistsAsUnavailableNeverAsALostRace`, `reportsAMissingBucketWithItsMitigation`, `reportsRefusedCredentialsWithTheirMitigation` (`E-OBJ-5`) | Verified |
| A listing returns every key under its prefix in key order without relying on `KeyCount` | `listsEveryPageInKeyOrderWithoutKeyCount` (a fake store's pages without `KeyCount`), and the contract's listing with two keys a page on SeaweedFS | Verified |
| The credentials come only from secret references | `ObjectStorageConfiguration` takes `access-key-id` and `secret-access-key` as references; `ObjectStorageConfigurationTest.readsACredentialThroughItsSecretReferenceAtEveryUse`; `S3ObjectStorageTest.asksForTheCredentialsAtEveryCallSoThatARotatedSecretApplies` | Verified |
| The demo slice works at its test level | SeaweedFS of `config/seaweedfs/compose.yml` is the image of `SeaweedFsFixture`, against which the contract test passes | Verified |

## Trace Targets

* dsn~object-storage-behind-one-port~1

## Planning Audit

Overall: PASS

Sources read: `AGENTS.md`, `PLAN.md`, this issue, ADR-155 (`dsn~object-storage-behind-one-port~1`), the backlog issues
it names, and the reference project's completed storage port of 2026-12-12 (its adapter, its fixture, and its
experiment on SeaweedFS's conditional create); the gap review of `merge-current-pr` on 2026-12-12; the nine documents
of the security assessment, `doc/design/constraints.md`, `error_code_config.yml`, and the gateway's `SecretStore`. The
module, the settings, and the SDK's HTTP client were confirmed by the maintainer on 2026-12-12 ("confirm all").

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | every criterion serves ADR-155, which exists | |
| trace-targets-exist | REQUIRED | PASS | `dsn~object-storage-behind-one-port~1` exists | |
| dependencies-done | REQUIRED | PASS | none | |
| open-questions-resolved | REQUIRED | PASS | readiness waits for the store's first user (G1); no encryption header, Amazon S3 encrypts by default (G2); both confirmed by the maintainer, 2026-12-12 | |
| scope-stays-in-bounds | FLAG | PASS | | |
| failure-paths-tested | FLAG | PASS | `409` retried and then unavailable, `404` and `403` as refusals, listings without `KeyCount`, a pinned image (G3, G4) | |
| scales-without-architecture-change | FLAG | PASS | several instances share one bucket; the conditional create decides races | |
| events-stay-the-source-of-truth | FLAG | PASS | no aggregate state | |
| built-as-the-gateways-own-client | FLAG | PASS | phase 2, plain configuration (build order) | |
| contract-derived-before-code | FLAG | PASS | the port's contract (precondition, postconditions, invariants, refusals, interruption) is in the design, before any code | |
