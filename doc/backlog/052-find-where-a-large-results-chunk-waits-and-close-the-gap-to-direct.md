# Find Where a Large Result's Chunk Waits and Close the Gap to Direct

**Milestone:** OS-2 (right after `define-and-prove-the-products-quality-goals-on-load-profiles`, before the partition
groups and the sharding demos, maintainer, 2026-12-12)

## Goal

`ddc-jdbc`'s large result through Traefik and the gateway reaches at least 70% of the direct baseline, the threshold of
ADR-193, on the `production-like` load profile of `define-and-prove-the-products-quality-goals-on-load-profiles` on AWS:
on one shared development machine the same measurement moved by 10 to 15 points between runs, too much to find the
remaining gap (maintainer, 2026-12-12: no extensive benchmarking of the local environment). Handed over from
`bring-large-results-and-batches-through-the-gateway-close-to-the-direct-baseline` on 2026-12-12 (maintainer: "confirm
all your suggestions"), which ended at 55%: 72 ms against 39 ms direct, 15 repeats through Traefik, with two fetches on
their way. Through that issue a chunk of 1000 rows kept costing about 0.75 ms in series, although neither the gateway
nor the driver is busy, and none of its measurements showed where that time goes: four changes that each removed one
estimated cost (the driver's fetches ahead, streaming, answers written without blocking, a binary row encoding) gained
almost nothing.

## Design (proposed, to be confirmed with the maintainer)

* **Measure before changing anything:** a wall-clock trace of one large result, one timestamp per stage and per chunk,
  in the driver, in Traefik (its access log of the WebSocket's frames, or a packet capture on the loopback), and in the
  gateway: the fetch sent, received by Traefik, received by the gateway, its chunk read from PostgreSQL, encoded,
  written, received by Traefik, received by the driver, parsed. A wall-clock profile of both JVMs (async-profiler in
  wall-clock mode, so that waiting threads show) on the same run. The result is the split of the 0.75 ms per chunk.
* **Then change only the stage the trace names,** and measure it in one run against the unchanged path (an option that
  turns it off, as `fetchesAhead=0` did), with 15 repeats.
* **On the production-like profile:** the trace and the benchmark run on 042's `production-like` environment, and the
  large result becomes one of its quality goals with that load profile.
* **Through Traefik, always:** the deployment keeps its reverse proxy (maintainer, 2026-12-12); the path without it is
  measured only to split the cost.
* **Security:** none expected; a trace stays in the test's own output and logs no row values.

## Dependencies

* `bring-large-results-and-batches-through-the-gateway-close-to-the-direct-baseline`
* `define-and-prove-the-products-quality-goals-on-load-profiles` (042: the production-like environment and its load
  profiles)

## Demo Slice (Rewind Bank)

Rewind Bank's transfer history reads through `ddc-jdbc` and Traefik at no less than 70% of PostgreSQL's driver direct.

## Acceptance Criteria

* A recorded trace splits a chunk's time between the driver, Traefik, the gateway, and PostgreSQL, with the median of
  each stage.
* On the production-like profile, `ddc-jdbc`'s large result through Traefik reaches no less than 70% of PostgreSQL's
  driver direct, as the median of 15 repeats with its spread, or the remaining gap has its measured stage and a
  confirmed owner.
* On the same profile, the other gateway paths below 70% on 2026-12-12 reach it too, or have their measured cause and
  a confirmed owner: PostgreSQL's driver's large result through the gateway's PostgreSQL protocol (51%) and psycopg's
  batches (57%).
* On the same profile, `ddc-jdbc`'s transaction adds no more than 2 ms to the direct median at the full volume, handed
  over from the same issue.
* Each change is measured in the same run against the path without it.

## Tasks

- [ ] Add the per-chunk timestamps and the wall-clock profile, and record the split.
- [ ] Change the stage the trace names, with its tests, and measure it.
- [ ] Update `doc/experiments/ddc-jdbc-benchmark.md` and the driver's user-guide page.

## Trace Targets

* `dsn~benchmark-a-client-against-its-direct-baseline~1` (ADR-193)
