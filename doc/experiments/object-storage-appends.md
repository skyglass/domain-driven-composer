# How Fast Does an Append-Only Log Take Events in Object Storage?

Experiment of `keep-objects-in-s3-compatible-storage-behind-one-port` (GH-49), 2026-12-13. The maintainer decided that
the event history and the transaction logs are append-only logs in S3-compatible object storage, batched the way Kafka
batches records into files, and that PostgreSQL keeps only checkpoints and current state, because PostgreSQL cannot
carry a million appends a second (maintainer, 2026-12-13). This experiment measures how fast one instance appends
events to SeaweedFS through the storage port of ADR-155, against appending them as rows to PostgreSQL.

## How it was measured

`ObjectStorageAppendBenchmarkIT` (`ddc-object-storage`, tag `Benchmark`), run once while no other
heavy job ran on the machine:

```shell
./mvnw -pl ddc-object-storage -am verify -Dtest=none -Dsurefire.failIfNoSpecifiedTests=false \
    -Dit.test=ObjectStorageAppendBenchmarkIT -Dtest.excludeTags=pending
```

| Part | Setting |
|---|---|
| Machine | one laptop, 14 cores, 30 GiB; every part in a container on it |
| Object storage | SeaweedFS 4.57 of `SeaweedFsFixture`, its defaults, `S3ObjectStorage` with a conditional create per object |
| Events | 200 bytes each |
| Batcher | Kafka's producer pattern: a batch is written as one object when its linger time since its first event passed or it reached 1 MiB, whichever comes first (`linger.ms`, `batch.size`); up to N batches in flight (`max.in.flight.requests`); a writer waits for its batch's object, as a client waits for its answer |
| PostgreSQL | 18, a container of its own with the default durable settings (`fsync` and `synchronous_commit` on), unlike the build's shared database; one row and one commit per save, 64 connections |

## Results

One conditional create per object size (50 each):

| Object | p50 ms | p99 ms | MiB/s at p50 |
|---|---|---|---|
| 1 KiB | 4.0 | 247.8 | 0.2 |
| 16 KiB | 4.1 | 6.7 | 4 |
| 256 KiB | 7.1 | 11.8 | 35 |
| 1 MiB | 16.3 | 22.5 | 62 |
| 4 MiB | 38.1 | 46.0 | 105 |

64 writers, 100 events each, by linger time:

| Linger | save p50 ms | save p99 ms | saves/s | events per object |
|---|---|---|---|---|
| 0 ms | 6.6 | 9.8 | 9,174 | 32 |
| 2 ms | 6.3 | 8.2 | 9,933 | 64 |
| 5 ms | 9.2 | 11.4 | 6,783 | 64 |
| 10 ms | 14.7 | 16.3 | 4,339 | 64 |
| 20 ms | 25.2 | 26.9 | 2,529 | 64 |

One instance under load, 8,192 writers with 50 events each, linger 5 ms:

| Batches in flight | save p50 ms | save p99 ms | saves/s | MiB/s | events per object |
|---|---|---|---|---|---|
| 1 | 23.5 | 46.1 | 313,884 | 60 | 6,302 |
| 4 | 17.8 | 25.0 | 440,455 | 84 | 2,864 |
| 8 | 17.1 | 32.6 | 440,073 | 84 | 2,643 |

PostgreSQL, 64 writers, one row and one durable commit per save:

| save p50 ms | save p99 ms | saves/s |
|---|---|---|
| 1.2 | 10.4 | 36,496 |

## What it shows

* **One object per save is the slow path; batching is the fast one.** A small object costs about 4 ms, whatever is in
  it, so a log that writes one object per save tops out at a few hundred saves a second per writer. Gathered into
  objects of thousands of events, one instance appended about 440,000 events a second, twelve times what PostgreSQL
  committed with 64 connections, while PostgreSQL did no work at all.
* **The answer costs a batch, not a commit.** Under load a save waited 17 to 24 ms (p50) for its batch's object,
  against about 1 ms for a PostgreSQL commit. Low load shows the trade-off of the linger time: with few writers a longer
  linger only adds waiting, so the batcher should send as soon as its batches in flight allow (Kafka's default linger
  of a few milliseconds) and let load fill the batches.
* **A few batches in flight matter; many do not.** Four in flight raised one instance from 314,000 to 440,000 events a
  second; eight added nothing here, where the single SeaweedFS container (84 MiB/s) became the limit.
* **A million events a second** needs about three such instances against this one SeaweedFS container; against Amazon S3,
  which scales per key prefix, the instances scale out without a shared bottleneck (to be measured on the
  production-like profile, `find-where-a-large-results-chunk-waits-and-close-the-gap-to-direct` and
  `define-and-prove-the-products-quality-goals-on-load-profiles`).

## Limits of this measurement

* One laptop, SeaweedFS and PostgreSQL in containers beside the benchmark; no network between them.
* SeaweedFS ran with its defaults; whether it syncs each object to disk before it answers was not checked, while
  PostgreSQL synced every commit. Amazon S3 stores an object redundantly before it answers.
* The batcher here is the benchmark's; positions, ordering per stream, and the expected-version check of the real log
  (a sequencer such as the Raft leader of ADR-196) are not part of it and add their own cost.
* PostgreSQL got 64 connections, a typical pool; 8,192 connections are not a realistic configuration for it.
* One run, without repeats; the numbers show the order of magnitude, not a quality goal.
