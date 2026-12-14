# How Many Entries a Second Does One Instance Group Commit?

Experiment of `run-one-raft-group-over-the-gateways-instances` (GH-51), 2026-12-13, for G2 of its changeset: the
instance group orders only metadata, such as the reference to an intake object and the positions it holds, while the
data stays in object storage (ADR-196, ADR-204). This experiment measures how many such entries a second one group of
three peers commits, and how long a proposal waits for its majority.

## How it was measured

`InstanceGroupThroughputBenchmarkTest` (`ddc-gateway`, tag `Benchmark`), run once while no other
heavy job ran on the machine (the benchmark's own report now records the load average at its start and end):

```shell
./mvnw -pl ddc-gateway -am install -DskipITs -Dtest=InstanceGroupThroughputBenchmarkTest \
    -Dtest.excludeTags=pending -Dsurefire.failIfNoSpecifiedTests=false
```

| Part | Setting |
|---|---|
| Machine | one laptop, Intel Core Ultra 7 165U, 14 threads, one SSD |
| Group | three peers of `RatisInstanceGroup` (Apache Ratis 3.3.1, gRPC) in one JVM, on loopback, with mutual TLS; each peer with its own directory on the same disk; election timeout 500 ms |
| Proposals | from a follower, which forwards them to the leader; each completes once a majority stored it; every entry with its own idempotency key |
| Entries | 256 B (the reference to one intake object), 4 KiB and 16 KiB (a compact list of its saves), 64 KiB (the limit, `E-DDC-59`) |
| Load | 1, 16, or 128 proposals in flight, 3 s warm-up and 10 s measured per row |

## Results

| Entry | In flight | entries/s | MiB/s | p50 ms | p99 ms |
|---|---|---|---|---|---|
| 256 B | 1 | 462 | 0.1 | 2.13 | 2.41 |
| 256 B | 16 | 7,262 | 1.8 | 2.13 | 2.90 |
| 256 B | 128 | 24,213 | 5.9 | 3.38 | 30.54 |
| 4 KiB | 1 | 464 | 1.8 | 2.13 | 2.30 |
| 4 KiB | 16 | 7,024 | 27.4 | 2.14 | 3.47 |
| 4 KiB | 128 | 17,903 | 69.9 | 4.52 | 44.40 |
| 16 KiB | 1 | 462 | 7.2 | 2.13 | 2.36 |
| 16 KiB | 16 | 5,407 | 84.5 | 2.68 | 6.40 |
| 16 KiB | 128 | 9,880 | 154.4 | 8.90 | 53.76 |
| 64 KiB | 1 | 457 | 28.6 | 2.13 | 3.48 |
| 64 KiB | 16 | 2,867 | 179.2 | 4.90 | 27.52 |
| 64 KiB | 128 | 2,117 | 132.3 | 42.70 | 154.70 |

## What it means

* **A proposal costs about 2.1 ms** before a majority has stored it, whatever its size up to 16 KiB: the round trip
  from the follower to the leader, the leader's write, and one follower's write and answer. Against the 16 ms (p50) of
  a 1 MiB object in SeaweedFS (`object-storage-appends.md`), the group adds little to the answer of ADR-204's write
  path, which waits for both.
* **Throughput comes from proposals in flight**, as the object store's does from batches in flight: 16 in flight
  give about 7,000 small entries a second at the same latency, and 128 give 24,000, with a longer tail (p99 31 ms).
* **One group carries the metadata of a million events a second with a wide margin.** In the object-storage
  measurement an intake object held 2,600 to 6,300 events of 200 bytes, so a million events a second become 160 to
  380 intake objects a second, about as many entries with one entry per object; one group commits about 460 a second
  with a single proposal in flight, 7,000 with 16, and 24,000 with 128.
* **Large entries are the limit, which is why they are refused:** at 64 KiB the group moves at most about 180 MiB/s
  and its tail grows to 155 ms with 128 in flight. Data belongs in object storage; an entry that grows with its data
  (`E-DDC-59`) would make the group the bottleneck.
* **Limits of this measurement:** three peers on one machine and one disk, on loopback, so no network latency between
  zones and no independent disks; the numbers are an upper bound for the CPU and disk work, and the round trip between
  zones (typically 1 to 2 ms on AWS) adds to every proposal's latency. The partition groups of
  `keep-every-partition-group-on-three-peers-and-lose-nothing-acknowledged` (OS-2) stay the way out if one group
  should ever not carry the target.
