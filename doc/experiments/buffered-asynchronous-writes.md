# How Fast Are Buffered Asynchronous Writes Answered and Applied?

Experiment of `buffer-asynchronous-writes-of-a-schema-in-the-gateway` (GH-70), 2026-12-16. ADR-149 answers an
asynchronous transaction once its batch is durable in the schema's write log in object storage, and ADR-210 applies
the log in batches with a savepoint per transaction. This experiment measures what a writing client waits for, by
flush interval, and what the savepoints cost at the apply.

## How it was measured

`BufferedWritesBenchmarkIT` (`sgc-gateway`, tag `Benchmark`), three runs, the last one reported:

```shell
source scripts/testcontainers-env.sh
./mvnw -pl sgc-gateway -am verify -Dtest=NONE -Dsurefire.failIfNoSpecifiedTests=false \
    -Dit.test=BufferedWritesBenchmarkIT -Dcucumber.it.test=NoCucumber -Dtest.excludeTags=pending
```

| Part | Setting |
|---|---|
| Machine | one laptop, 14 cores, 30 GiB; load average 2.4 before and 3.1 after the run, other work running beside it |
| Object storage | SeaweedFS of `SeaweedFsFixture`, its defaults, `S3ObjectStorage` |
| Instance group | one Raft peer, `InstanceGroupPeers.alone` |
| Writers | 64 at once, 100 asynchronous transactions each, one `INSERT` per transaction; a writer waits for each answer |
| Write log | `ObjectStorageBufferedWriteLog`, flush size 1 MiB, a new log per flush interval after one warm-up round |
| Apply | `BufferedBatchApplierUseCase` with the PostgreSQL provider, 100 transactions per batch, the DBA login |
| PostgreSQL | 18, the build's shared database (`fsync=off`), so the apply numbers compare the variants and are not a durable throughput |

## Results

Answer latency of 6,400 asynchronous transactions per flush interval:

| Flush interval | p50 ms | p99 ms | p99 ms after each writer's first | max ms | transactions/s |
|---|---|---|---|---|---|
| 1 ms | 9.3 | 292.3 | 13.5 | 292.5 | 5,177 |
| 2 ms (default) | 9.4 | 504.6 | 16.3 | 504.8 | 4,349 |
| 5 ms | 12.4 | 662.8 | 16.6 | 662.9 | 3,357 |
| 10 ms | 17.5 | 851.3 | 21.6 | 851.3 | 2,463 |

After the fix of the first write (GH-98, 2026-12-18; load average 2.6 before and 2.5 after, one run):

| Flush interval | p50 ms | p99 ms | p99 ms after each writer's first | max ms | transactions/s |
|---|---|---|---|---|---|
| 1 ms | 9.9 | 19.7 | 19.7 | 19.9 | 6,312 |
| 2 ms (default) | 10.5 | 17.4 | 17.4 | 17.6 | 6,000 |
| 5 ms | 13.0 | 19.8 | 19.8 | 19.9 | 4,857 |
| 10 ms | 17.8 | 23.4 | 23.4 | 23.6 | 3,543 |

Apply of 32,000 transactions in 320 batches:

| Apply | seconds | transactions/s |
|---|---|---|
| The gateway: a savepoint and the session's `search_path` per transaction, each write prepared as the client sent it | 10.97 | 2,916 |
| Plain JDBC, no savepoints | 1.34 | 23,824 |
| Plain JDBC, a savepoint per transaction | 3.51 | 9,109 |
| Plain JDBC, a savepoint and `set_config(search_path)` per transaction | 4.92 | 6,502 |

## What it means

* **The answer:** a client waits about 9 ms for an asynchronous transaction at the default flush interval of 2 ms,
  and 16 ms at p99. A longer interval only adds waiting: at 10 ms the answer takes twice as long and fewer
  transactions are answered per second, because 64 waiting writers fill a batch sooner than any interval.
* **The first write of a newly opened log waited longer, and no longer does:** each writer's first transaction waited
  0.3 to 0.9 s, the longer the more the log already held. The cause was the gateway's: a new log numbered its objects
  from 1 in the group's term, so its first upload tried every key an earlier log of the same term had taken, one
  conditional create each, as an instance restarted while its group kept its leader would too. A log now numbers its
  objects from its start time in microseconds, and the first write waits no longer than the others.
* **The first write into a new bucket** took 439 ms on SeaweedFS (one run, GH-98), far below the object storage's
  request timeout (`sgc.gateway.object-storage.request-timeout`, 30 s) and the group's (`5s`), so no warm-up is
  needed.
* **The savepoints cost a factor of about 2.6** in plain JDBC (23,824 against 9,109 per second), and the
  `search_path` of each transaction a further 30%. The gateway's apply is about half as fast again as the plain
  JDBC variant with both, from preparing each write as the client sent it and from reading the log from object
  storage. The savepoints stay: they keep one failing transaction from rolling back its batch (ADR-210).
* **The defaults stay:** `sgc.gateway.buffer.flush-interval` stays `2ms`, within the noise of 1 ms and clearly
  better than 5 or 10 ms, and `sgc.gateway.buffer.flush-size` stays `1MB`, which these batches of one transaction
  per writer never reached.

## Limits

* One laptop, every part in a container on it, other work beside it; one Raft peer, where a group of three adds a
  round trip to the answer (`instance-group-throughput.md`).
* The shared database runs without `fsync`, so the apply numbers compare the variants with each other only.
