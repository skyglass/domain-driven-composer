# Transaction Logs in Object Storage

Backlog issue `probe-transaction-logs-in-object-storage` (GH-54) asks, before any code depends on it, whether the
proprietary format of the transaction log works on object storage, and how fast (ADR-155, ADR-196, and ADR-156,
whose item is `dsn~transaction-log-in-object-storage~1`). Iceberg is not part of it; it moved to OS-2 (maintainer,
2026-12-13).

## Setup

`TransactionLogProbeIT` (`sgc-gateway`, tag `Slow`), run on 2026-12-13:

* SeaweedFS of `SeaweedFsFixture`, through `S3ObjectStorage` with conditional creates;
* the instance group of `run-one-raft-group-over-the-gateways-instances` on one peer, and on three peers with mutual
  TLS, all in one JVM on one laptop (14 processors);
* an entry of 200 bytes; a batch of 1, 10, 100, or 1,000 entries spread over 4 logs; 20 measured batches after 3
  warm-up batches per size.

The machine was busy with other work: the load average was 13.9 at the start and 13.7 at the end, on 14 processors. The
latencies below are therefore upper bounds; the probe gives the order of magnitude and proves the behavior, the
production-like profile of OS-2 measures the numbers (`define-and-prove-the-products-quality-goals-on-load-profiles`).

## The format

* **Intake:** an instance uploads a mixed batch, with entries of every log it received writes for, as one immutable
  object `intake/<instance-id>/<raft-term>/<sequence>` with a conditional create.
* **Commit:** the instance proposes the batch's metadata to the instance group: the object key and the number of
  entries of each log, about 50 bytes however large the batch is. The group's state machine gives the entries their
  positions per log, in commit order.
* **Compaction:** a compactor reads the committed batches in commit order and writes one object per log and batch,
  `logs/<log-id>/<first-position>` (zero-padded, so that a listing gives the position order), with a conditional
  create. Each object carries its positions and a SHA-256 checksum chained over the previous object's last checksum and
  every entry with its position.

## Results

A batch, uploaded under `intake/` and committed in the instance group, until the commit answered:

| Peers | Entries | Bytes | p50 ms | p99 ms |
|---|---|---|---|---|
| 1 | 1 | 216 | 18.1 | 37.2 |
| 1 | 10 | 2,115 | 16.1 | 28.0 |
| 1 | 100 | 21,105 | 15.2 | 28.0 |
| 1 | 1,000 | 211,005 | 18.6 | 28.8 |
| 3, proposed on a follower | 1 | 216 | 49.6 | 84.0 |
| 3, proposed on a follower | 10 | 2,115 | 26.4 | 53.1 |
| 3, proposed on a follower | 100 | 21,105 | 40.5 | 80.8 |
| 3, proposed on a follower | 1,000 | 211,005 | 35.6 | 51.2 |

* **Compaction:** 12 mixed batches of 5 entries over 3 logs, written by three instances, became 36 per-log objects in
  495 ms; reading each log back gave every entry once, in position order, with an unbroken checksum chain.
* **Two compactors racing:** for 20 positions claimed by two compactors at once, exactly one created each object, the
  other was told that it lost, and every stored object held its winner's bytes.

## Analysis

* **The format works on object storage.** Conditional creates make every object immutable and every claim exclusive:
  no lock, no lease, and no second writer can overwrite an intake batch or a compacted position.
* **A batch's latency does not grow with its size up to 1,000 entries.** The object write and the commit dominate; a
  batch of 211 KB takes about as long as one of 216 bytes. Batching is therefore what makes the log fast: a million
  events a second need about 1,000 batches a second of 1,000 entries, which several instances writing in parallel reach
  with batches in flight, as `object-storage-appends.md` measured.
* **Three peers add one round trip between them:** about 10 to 30 ms more than one peer on this busy machine, against
  about 2 ms through the group alone (`instance-group-throughput.md`); the rest is the machine's load.

## Not answered here

* The latency between zones, and on Amazon S3: OS-2's production-like profile.
* Restarting a compactor in the middle of a batch: the compactor issue `compact-the-transaction-log-into-day-objects`.
