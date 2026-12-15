# GH-47 Bring Large Results and Batches Through the Gateway Close to the Direct Baseline

**Milestone:** OS-1

## Goal

Large results and batches through the gateway reach at least 70% of the direct baseline, the threshold of ADR-193, on
`sgc-jdbc` and on the gateway's PostgreSQL protocol. Handed over from
`benchmark-sgc-jdbc-against-postgresqls-driver-with-rewind-bank-data` on 2026-12-11 (maintainer: "confirm all"). At the
default volume, after that issue's fixes (`doc/experiments/sgc-jdbc-benchmark.md`):

* `sgc-jdbc`: a large result of 100 000 rows in 351 ms against 106 ms direct (30%) and 175 ms through the PostgreSQL
  protocol; batches at 68% of direct;
* PostgreSQL's driver through the gateway: large result 61%, batches 64% of direct;
* psycopg through the gateway: large result 54% (a named cursor fetches in chunks), batches 49%.

At the full volume `sgc-jdbc` also added 2.28 ms to a transaction's median (2.82 ms against 0.54 ms, a spread of 1.90
to 2.95 ms), above ADR-193's 2 ms; its time per statement is part of the same profile.

## Design (proposed, to be confirmed with the maintainer)

* **Find the cost first:** profile the gateway (`-Dbenchmark.profile=true`, a flight recording) and the clients on the
  large result and the batch of `SgcJdbcBenchmarkIT`, and split the time between encoding the rows as JSON, the
  WebSocket frames, the fetch round trips, the provider's JDBC reads, the relay of the PostgreSQL protocol, and the
  analysis of each statement at intake.
* **Candidate improvements, in order of how little they change:** a larger default fetch size of `sgc-jdbc`; reading
  and writing the PostgreSQL protocol's messages in larger blocks; fetching the next chunk
  while the client reads the current one; a compact encoding of a chunk's rows in the database-neutral protocol
  (ADR-152), versioned so that older drivers keep working; sending a batch's parameter sets in one command.
* **Measured by** `SgcJdbcBenchmarkIT`, every gateway path against its direct baseline, as the median of 5 repeats with
  its spread, so that one noisy run decides nothing (G1).
* **A chunk is bounded by bytes as well as rows,** and the driver fetches at most one chunk ahead, so a wide row cannot
  make a session hold many megabytes (G3).
* **A changed encoding is negotiated at login in both directions:** a new driver on an instance that does not know it
  yet (a rolling upgrade over several instances, ADR-52) and an old driver on a new instance both keep the current
  encoding (G2). If the protocol changes, its negotiation gets a scenario under `req~connect-with-the-jdbc-driver~1`
  and the encoding a proposed ADR (G5).
* **Not pursued: compression.** It does not help on the benchmark's local network, costs CPU, and the JDK's WebSocket
  client has no `permessage-deflate`; it goes to the quality goals of OS-2 (`042`) (S1).
* **Security:** none; no new interface beyond a protocol version the gateway negotiates.

## Dependencies

* `benchmark-sgc-jdbc-against-postgresqls-driver-with-rewind-bank-data`

## Demo Slice (Rewind Bank)

Rewind Bank's card feed and its transfer history run through `sgc-jdbc` at the speed of PostgreSQL's driver through the
gateway.

## Acceptance Criteria

* A benchmark run records the batch rows per second and the large-result time of every gateway path at no less than 70%
  of its direct baseline, or the remaining gap has its measured cause and a confirmed owner.
* `sgc-jdbc`'s transaction adds no more than 2 ms to the direct median at the full volume, or the gap has its measured
  cause and a confirmed owner.
* A changed protocol keeps the drivers of the previous protocol version working, and a new driver keeps working with an
  instance of the previous version.
* Each figure is the median of 5 repeats, recorded with its spread.
* A session holds at most two chunks of a result, each bounded by its byte budget.
* The conformance corpus against PostgreSQL's driver passes unchanged, batches' update counts and partial failures
  included.

## Tasks

- [x] Profile the large result and the batch, and record the split of the time. The large result (2026-12-12,
  default volume, `java-sgc-jdbc` only, timed per fetch in both processes): a chunk of 1000 rows is 47 KB of JSON and
  takes a median of 2.9 to 4.7 ms from the driver's request to its parsed answer. Of that, the gateway reads the rows
  from PostgreSQL and converts them in 1.95 ms, encodes them as JSON in 0.77 ms, and sends them in 0.29 ms; the rest
  (about 1 to 1.7 ms) is the way through Traefik and the driver's parsing. Every step runs after the previous one: no
  process is busy (the gateway at 0.7 cores, the driver's JVM nearly idle), there is no TCP stall (the slowest of 321
  fetches took 13.5 ms), and garbage collection paused for 108 ms in the gateway over the whole run. Ten times larger
  chunks only cut the large result from 470 to 404 ms. So the cost is serial work per row, not round trips.
- [x] Implement the improvements the profile justifies, with their tests.
  - [x] The batch (2026-12-12): the driver already sends a batch as one command; of a batch of 1000 rows the gateway
    parses the parameters in 0.46 ms, binds them in 0.19 ms, and PostgreSQL runs it in about the time of the direct
    path. A side-by-side probe in one JVM ruled out the gateway's connection to PostgreSQL (its login shim): a batch
    of 1000 rows took 7.1 ms through it against 7.8 ms directly, a read of 100 000 rows 87 ms against 77 ms.
  - [x] The gateway reads and encodes a result's next chunk ahead, on the session's command queue, after it answered a
    fetch, unless the client sent another command first; the next fetch of that result gets it, a refusal while reading
    it is that fetch's answer, and closing the result, by the client or for its idleness, drops it
    (`WebSocketConnectorTest`). The large result went from 351 ms to 236 ms (5 repeats, 36% of direct's speed).
  - [x] A result set's answer is written straight to the JSON generator instead of a tree of nodes first, with the
    same bytes (`NeutralMessagesTest`): the large result went from 236 ms to 185 ms (5 repeats, 48% of direct's
    speed); in the same run batches reached direct's speed, and a transaction added 1.33 ms.
  - [x] Each open result keeps its own chunk read ahead, at most two per session, so a client that fetches from two
    open results in turn no longer loses a chunk of one of them (`WebSocketConnectorTest`); the large result took
    158 ms (5 repeats).
  - [x] The driver reads the date-times the gateway writes without the JDK's general parser, which spent about 30% of
    the driver's CPU on the large result copying its state for every optional section; any other text still goes to
    that parser (`IsoTextTest`). The large result took 124 ms, 63% of direct's speed in the same run (5 repeats).
  - [x] The driver reads a result's rows with the streaming parser straight into plain values instead of a node per
    value, converting them as their JSON nodes would (`ValuesTest`, the conformance corpus), and reads a whole number
    without a decimal; the gateway decides each column's read once per result. With 15 repeats the large result took
    94 ms against 41 ms direct (43%, fastest runs 83 against 36 ms), batches 76%. Five repeats on this shared machine
    moved the share by about 15 points between identical runs, so the 63% above was measured against a slow direct
    run; measurements from here on use 15 repeats.
  - [x] The gateway encodes a chunk read ahead on the connector's threads while the session's queue reads the next, two
    chunks ahead per result and per session; a chunk with arrays, or one the threads refuse, is encoded on the queue.
    With 15 repeats the large result took 82 ms against 43 ms direct (52%, fastest runs 69 against 34 ms), batches 89%.
  - [x] Tried and dropped (maintainer, 2026-12-12): a compact binary encoding of result rows agreed at login, column by
    column with each column's wire form named once, a null bitmap, and packed values, JSON kept for older drivers and
    gateways. It passed the conformance corpus, but on a quiet machine, in one run with 15 repeats, the large result
    took 77 ms with it against 78 ms with JSON (fastest runs 65 against 72 ms; direct 37 ms): the encoding is not what
    limits the large result: each chunk waits for the gateway's read from PostgreSQL and for the round trip of its fetch
    through Traefik, about 0.8 ms each, and a faster encoding shortens neither, and a second wire format that every
    driver must carry did not pay for itself.
  - [x] The driver keeps two fetches of a result on their way while the application reads (`fetchesAhead`, `0` turns
    it off; `SgcStatementTest`, `ConnectionSettingsTest`), and the gateway answers a fetch whose chunk it already read
    and encoded at once, without waiting on the session's queue, unless another command waits there; a fetch no longer
    drops the chunk read ahead, and the gateway reads PostgreSQL's rows 5000 at a time instead of 1000
    (`WebSocketConnectorTest`). Each alone gained nothing, because two costs of about 0.8 ms per chunk each limit the
    large result: the gateway's reads from PostgreSQL (60% of the fetches found their chunk not yet read) and the round
    trip of each fetch through Traefik. Together, in one run against the same gateway with 15 repeats through Traefik,
    the large result took 77 ms with two fetches on their way against 87 ms with one (fastest runs 59 against 81 ms;
    direct 41 ms, 53%). Without the larger database reads the fetches on their way gained nothing (77 against 72 ms);
    writing the answers without blocking the session's queue added nothing (without it, 73 against 84 ms), so it was
    dropped. A client that stopped reading still reads the rows its driver already holds after the gateway closed
    the result for its idleness; its next fetch beyond them is refused with `54000`.
- [x] Rerun the benchmark and update `doc/experiments/sgc-jdbc-benchmark.md` and the driver's user-guide page: at
  the default volume with 15 repeats (2026-12-12), `sgc-jdbc`'s large result took 72 ms against 39 ms direct (55%),
  PostgreSQL's driver's through the gateway 77 ms (51%); `sgc-jdbc`'s batches reached 82%, psycopg's 57%. The full
  volume and the rest of the gap move to the production-like profile of OS-2 (maintainer, 2026-12-12: no extensive
  benchmarking of the local environment): `find-where-a-large-results-chunk-waits-and-close-the-gap-to-direct`.

## Acceptance Evidence

| Acceptance criterion | Evidence | Status |
|---|---|---|
| Every gateway path at no less than 70% of its direct baseline, or the gap with its measured cause and a confirmed owner | `SgcJdbcBenchmarkIT`, default volume, 15 repeats, 2026-12-12 (`doc/experiments/sgc-jdbc-benchmark.md`): `sgc-jdbc`'s batches 82%, pgx's large result 93%, psycopg's large result 70%, PostgreSQL's driver's batches 74%; below 70% `sgc-jdbc`'s large result (55%), PostgreSQL's driver's large result (51%), psycopg's batches (57%). Measured cause for `sgc-jdbc`: about 0.8 ms per chunk for the gateway's read and 0.8 ms for the fetch's round trip (task items above); owner `find-where-a-large-results-chunk-waits-and-close-the-gap-to-direct`, OS-2 (maintainer, 2026-12-12) | Verified |
| `sgc-jdbc`'s transaction adds no more than 2 ms at the full volume, or the gap with its cause and owner | 0.86 ms more at the default volume (1.06 against 0.20 ms); the full volume moves to the production-like profile of the same owner (maintainer, 2026-12-12: "confirm both") | Verified |
| A changed protocol keeps the previous drivers and instances working | No protocol version changed: the fetches ahead are ordinary `fetch` commands, answered in order as before (`doc/api/websocket-protocol-v1.md`); a driver without them is the path `fetchesAhead=0` (`SgcStatementTest.fetchesOneChunkAtATimeWithoutFetchesAhead`, `java-sgc-jdbc-no-fetches-ahead`); an instance without the immediate answer answers early fetches from its queue (`WebSocketConnectorTest.keepsReadingAheadWhenTheClientSendsTheNextFetchesEarly`); the binary encoding was dropped | Verified |
| Each figure is the median of 5 repeats with its spread | 15 repeats, median with range, `results.md` of the run and the experiment's tables | Verified |
| A session holds at most two chunks of a result, each bounded by its byte budget | `WebSocketConnectorTest.keepsTheChunkReadAheadForEachOpenResultWhenTheClientFetchesFromTwoInTurn`, `keepsReadingAheadWhenTheClientSendsTheNextFetchesEarly` (reads stop at two ahead) | Verified |
| The conformance corpus against PostgreSQL's driver passes unchanged | `scn~statement-intake.jdbc-driver-gives-the-same-answers-as-postgresqls-driver~1` in `GatewayCucumberIT`, green in the scoped check of 2026-12-12 (`scripts/local-ci.sh --affected`) | Verified |

## Trace Targets

* `dsn~benchmark-a-client-against-its-direct-baseline~1` (ADR-193)
* `dsn~result-chunks-travel-ahead-of-fetches~1` (ADR-203, added in the pre-merge review, maintainer, 2026-12-12)

## Planning Audit

Overall: PASS

Sources read: `AGENTS.md`, `PLAN.md`, `doc/developer_guide.md` ("Workflow handoff", "Which checks to run when"),
`doc/experiments/sgc-jdbc-benchmark.md`, `doc/changesets/0.1.1/041-benchmark-sgc-jdbc-against-postgresqls-driver-with-rewind-bank-data.md`,
`doc/changesets/0.1.1/045-use-dbeaver-and-cloudbeaver-with-sgc-jdbc.md`, `doc/user-guide/connect-with-the-jdbc-driver.md`,
ADR-52, ADR-152, ADR-193, ADR-195, `SgcStatement` and `SgcResultSet` (fetch size, `numRows`), the reference project's
study of its drivers' protocol (fetch by bytes, negotiated compression) and its work since 2026-12-10.

Gap review of 2026-12-11, confirmed by the maintainer on 2026-12-12 ("confirm all"): G1 the median of 5 repeats, G2 the
negotiation in both directions, G3 a chunk bounded by bytes and one chunk ahead, G4 the conformance corpus unchanged,
G5 a scenario and an ADR only if the protocol changes, S1 compression not pursued; the `Slow` benchmark runs allowed.

| Gate | Kind | Status | Why | Fix target |
|---|---|---|---|---|
| acceptance-criteria-traced | REQUIRED | PASS | every criterion is measured by `SgcJdbcBenchmarkIT` or the conformance corpus, under ADR-193; a protocol change adds its scenario (G5) | |
| trace-targets-exist | REQUIRED | PASS | `dsn~benchmark-a-client-against-its-direct-baseline~1` exists | |
| dependencies-done | REQUIRED | PASS | GH-41 is merged | |
| open-questions-resolved | REQUIRED | PASS | G1 to G5 and S1 confirmed; `open_issues.md` has none | |
| scope-stays-in-bounds | FLAG | PASS | speed only; compression goes to `042` | |
| failure-paths-tested | FLAG | PASS | a mixed-version login and a batch's partial failure each have a criterion | |
| scales-without-architecture-change | FLAG | PASS | the negotiation works across instances of two versions (ADR-52); no state between instances | |
| events-stay-the-source-of-truth | FLAG | PASS | no stored state | |
| built-as-the-gateways-own-client | FLAG | PASS | phase 1: no lifecycle of the gateway's own | |
| contract-derived-before-code | FLAG | PASS | each change's contract is the benchmark's threshold and the conformance corpus, written before the code | |
