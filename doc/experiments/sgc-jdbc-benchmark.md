# What sgc-jdbc Costs Against PostgreSQL's Driver

What a client pays for going through the gateway, measured with Rewind Bank's data on 2026-12-11
(`benchmark-sgc-jdbc-against-postgresqls-driver-with-rewind-bank-data`), by the method of ADR-193
(`dsn~benchmark-a-client-against-its-direct-baseline~1`). The benchmark found four defects; the results below are after
their fixes, and the gaps that remain have an owner.

## How it was measured

`SgcJdbcBenchmarkIT` (tags `Benchmark` and `ReverseProxy`, on demand; about 2 minutes at the default volume) creates
Rewind Bank's tables in a schema of its own (`bench_bank`: accounts, transfers, card feed) and runs the same workload on
nine paths:

| Path | Client | Route |
|---|---|---|
| `java-direct` | PostgreSQL's JDBC driver | PostgreSQL |
| `java-gateway-postgresql` | PostgreSQL's JDBC driver | Traefik (TLS passed through), the gateway's PostgreSQL protocol, PostgreSQL |
| `java-sgc-jdbc` | `sgc-jdbc` | Traefik, the gateway's WebSocket protocol, PostgreSQL |
| `psycopg-direct`, `psycopg-gateway` | psycopg 3 in `python:3.12-slim` | PostgreSQL, or Traefik and the gateway's PostgreSQL protocol |
| `pgx-direct`, `pgx-gateway` | pgx v5 in `golang:1.25` | the same |
| `java-sgc-jdbc-no-fetches-ahead` | `sgc-jdbc` with `fetchesAhead=0` | as `java-sgc-jdbc`, one fetch at a time |
| `java-sgc-jdbc-no-proxy` | `sgc-jdbc` | the gateway's WebSocket protocol without Traefik, to split Traefik's share |

One repeat is 2000 single-row reads, 500 single-row writes, 300 transactions that book a transfer (two updates and an
insert), 10 batches of 1000 card feed rows, and a large result of the transfers fetched in chunks of 1000 (pgx reads it
in one stream). Each path warms up with a quarter of it, then repeats it three times; the table gives the median and
the range. The gateway runs in a process of its own (heap 1 GiB), so its CPU and heap are its own; every client logs in
with the same role over TLS with `verify-full`. Options: `-Dbenchmark.volume=full` (1 000 000 accounts, 10 000 000
transfers, a large result of 1 000 000 rows), `-Dbenchmark.repeats`, `-Dbenchmark.paths`, `-Dbenchmark.fetchSize`,
and `-Dbenchmark.profile=true` for a flight recording of the gateway. Its report is
`sgc-gateway/target/sgc-jdbc-benchmark/results.md`.

Java 25.0.5.1, Linux 7.3.4 (Fedora 44), 14 cores, PostgreSQL 18.7 (`postgres:18`, defaults), PostgreSQL's JDBC
driver 42.7.14, `sgc-jdbc` 0.1.1, Traefik v3, all on one machine.

## Results at the default volume

10 000 accounts and 100 000 transfers; latencies in ms, throughput per second. Measured on 2026-12-12 after
`bring-large-results-and-batches-through-the-gateway-close-to-the-direct-baseline`, with 15 repeats: on this shared
machine five repeats moved a share by up to 15 points between identical runs.

| Metric | java-direct | java-gateway-postgresql | java-sgc-jdbc | java-sgc-jdbc-no-fetches-ahead | java-sgc-jdbc-no-proxy | psycopg-direct | psycopg-gateway | pgx-direct | pgx-gateway |
|---|---|---|---|---|---|---|---|---|---|
| read.p50 | 0.04 (0.03–0.08) | 0.16 (0.14–0.27) | 0.33 (0.31–0.69) | 0.33 (0.31–0.40) | 0.23 (0.21–0.24) | 0.04 (0.02–0.06) | 0.16 (0.14–0.19) | 0.04 (0.02–0.04) | 0.15 (0.14–0.16) |
| read.p95 | 0.07 (0.04–0.16) | 0.25 (0.23–0.46) | 0.46 (0.43–1.21) | 0.45 (0.43–0.56) | 0.33 (0.30–0.35) | 0.08 (0.07–0.09) | 0.26 (0.23–0.31) | 0.05 (0.04–0.06) | 0.23 (0.22–0.27) |
| read.p99 | 0.10 (0.06–0.23) | 0.32 (0.28–0.57) | 0.55 (0.49–1.60) | 0.55 (0.50–0.70) | 0.40 (0.36–0.43) | 0.12 (0.10–0.15) | 0.33 (0.30–0.39) | 0.08 (0.07–0.11) | 0.28 (0.27–0.34) |
| write.p50 | 0.04 (0.03–0.08) | 0.17 (0.16–0.25) | 0.33 (0.28–0.63) | 0.32 (0.28–0.38) | 0.22 (0.19–0.24) | 0.06 (0.02–0.07) | 0.17 (0.15–0.19) | 0.05 (0.02–0.05) | 0.16 (0.13–0.18) |
| write.p95 | 0.07 (0.04–0.16) | 0.28 (0.23–0.42) | 0.46 (0.41–0.95) | 0.45 (0.41–0.57) | 0.33 (0.30–0.35) | 0.10 (0.04–0.12) | 0.27 (0.24–0.40) | 0.06 (0.03–0.09) | 0.25 (0.21–0.28) |
| write.p99 | 0.12 (0.05–0.25) | 0.35 (0.30–0.52) | 0.57 (0.49–1.15) | 0.52 (0.49–0.72) | 0.39 (0.35–0.43) | 0.16 (0.06–0.19) | 0.34 (0.30–0.58) | 0.11 (0.04–0.15) | 0.31 (0.25–0.34) |
| transaction.p50 | 0.20 (0.15–0.39) | 0.84 (0.74–1.17) | 1.06 (0.94–1.68) | 1.03 (0.91–1.16) | 0.62 (0.53–0.71) | 0.30 (0.13–0.32) | 0.91 (0.82–1.22) | 0.21 (0.11–0.22) | 0.80 (0.74–0.83) |
| transaction.p99 | 0.37 (0.28–0.81) | 1.48 (1.28–2.38) | 1.54 (1.36–2.86) | 1.57 (1.41–1.91) | 1.00 (0.90–1.16) | 0.54 (0.47–0.61) | 1.58 (1.38–3.65) | 0.37 (0.33–0.49) | 1.35 (1.19–1.84) |
| transactions-per-second | 4919 (2473–6162) | 1123 (812–1310) | 917 (572–1028) | 950 (820–1059) | 1565 (1379–1785) | 3847 (2897–5113) | 1053 (711–1167) | 4667 (4128–6400) | 1181 (1117–1297) |
| batch-rows-per-second | 166538 (118802–198197) | 123398 (93711–142334) | 137135 (85647–172182) | 153284 (122195–175280) | 146916 (105034–173021) | 114314 (99037–131154) | 65074 (53109–70591) | 163788 (119076–205207) | 160923 (99246–175055) |
| large-result.ms | 39.37 (35.06–95.80) | 76.59 (65.32–113) | 71.88 (61.28–156) | 86.57 (75.69–96.20) | 75.33 (57.75–105) | 121 (106–140) | 173 (154–191) | 29.09 (25.95–36.46) | 31.16 (29.42–43.50) |
| gateway.cpu-cores | 0.07 (0.03–0.32) | 0.55 (0.48–1.40) | 0.73 (0.69–1.34) | 0.69 (0.65–0.83) | 0.86 (0.81–0.92) | 0.02 (0.02–0.02) | 0.51 (0.51–0.51) | 0.02 (0.02–0.02) | 0.52 (0.52–0.52) |
| gateway.heap-mib | 66.23 (65.23–68.23) | 321 (142–616) | 540 (293–612) | 564 (252–617) | 557 (339–650) | 358 (358–358) | 648 (648–648) | 449 (449–449) | 654 (654–654) |

## Results at the full volume

1 000 000 accounts and 10 000 000 transfers; the large result has 1 000 000 rows. Measured on 2026-12-11, before
the improvements of `bring-large-results-and-batches-through-the-gateway-close-to-the-direct-baseline`; it is measured
again on the production-like profile (`find-where-a-large-results-chunk-waits-and-close-the-gap-to-direct`). The run took 2 min 18 s after the
data was loaded.

| Metric | java-direct | java-gateway-postgresql | java-sgc-jdbc | psycopg-direct | psycopg-gateway | pgx-direct | pgx-gateway |
|---|---|---|---|---|---|---|---|
| read.p50 | 0.19 (0.10–0.24) | 0.35 (0.32–0.52) | 0.77 (0.65–1.09) | 0.09 (0.08–0.09) | 0.32 (0.32–0.54) | 0.06 (0.06–0.06) | 0.25 (0.24–0.26) |
| read.p95 | 0.33 (0.28–0.47) | 0.59 (0.52–0.79) | 1.15 (0.97–1.74) | 0.31 (0.19–0.38) | 0.48 (0.47–0.98) | 0.16 (0.13–0.21) | 0.41 (0.38–0.42) |
| read.p99 | 0.45 (0.38–0.57) | 0.96 (0.65–1.05) | 1.77 (1.28–2.06) | 0.41 (0.28–0.58) | 0.58 (0.56–2.01) | 0.35 (0.33–0.37) | 0.49 (0.46–0.50) |
| write.p50 | 0.08 (0.06–0.13) | 0.35 (0.34–0.41) | 0.64 (0.52–0.81) | 0.08 (0.07–0.09) | 0.30 (0.26–0.48) | 0.06 (0.06–0.06) | 0.24 (0.24–0.27) |
| write.p95 | 0.16 (0.12–0.28) | 0.52 (0.50–0.65) | 0.90 (0.81–1.17) | 0.14 (0.13–0.20) | 0.45 (0.45–0.68) | 0.11 (0.11–0.12) | 0.40 (0.39–0.45) |
| write.p99 | 0.22 (0.16–0.51) | 0.65 (0.59–0.79) | 1.00 (0.97–1.40) | 0.20 (0.18–0.25) | 0.55 (0.52–0.78) | 0.15 (0.14–0.19) | 0.47 (0.45–0.58) |
| transaction.p50 | 0.54 (0.37–0.80) | 1.84 (1.64–2.70) | 2.82 (1.90–2.95) | 0.45 (0.38–0.48) | 1.83 (1.68–2.30) | 0.31 (0.30–0.33) | 1.47 (1.36–1.47) |
| transaction.p99 | 1.22 (0.78–1.50) | 2.98 (2.62–4.63) | 4.02 (2.75–12.25) | 1.07 (1.05–1.09) | 3.09 (2.99–6.06) | 0.70 (0.63–0.75) | 2.22 (2.15–2.34) |
| transactions-per-second | 1784 (1224–2288) | 533 (361–601) | 349 (285–523) | 2032 (2030–2568) | 541 (407–569) | 3001 (2976–3184) | 674 (672–706) |
| batch-rows-per-second | 101512 (97194–111409) | 75056 (60067–80328) | 43255 (42766–78948) | 75134 (65827–91491) | 41697 (40197–51656) | 134434 (127181–144806) | 113081 (109665–114736) |
| large-result.ms | 1030 (826–1043) | 1585 (1375–1594) | 3704 (3497–4001) | 1753 (1715–1794) | 2894 (2824–2917) | 426 (415–434) | 486 (479–497) |
| gateway.cpu-cores | 0.04 (0.04–0.13) | 0.64 (0.63–1.03) | 0.70 (0.54–0.98) | 0.02 (0.02–0.02) | 0.50 (0.50–0.50) | 0.02 (0.02–0.02) | 0.84 (0.84–0.84) |
| gateway.heap-mib | 57.91 (56.91–57.91) | 394 (323–618) | 597 (591–612) | 465 (465–465) | 628 (628–628) | 240 (240–240) | 585 (585–585) |

## What it found, and what was fixed

| # | Finding | Cause | Fix |
|---|---|---|---|
| F1 | Reading a `timestamptz` column through the gateway failed (`Cannot convert the column of type TIMESTAMPTZ to LocalDateTime`) | PostgreSQL's driver reports `timestamptz` and `timetz` as `TIMESTAMP` and `TIME` and refuses them as local values (DB-9) | the provider reads its zoned type names with their offset; `sgc-jdbc` answers `getString` as PostgreSQL's driver does; both types are in the conformance corpus |
| F2 | Every statement through the gateway's PostgreSQL protocol took 42 ms longer, on all three clients (8 transactions per second) | the gateway's connection to PostgreSQL left Nagle's algorithm on, so each small message waited for PostgreSQL's delayed acknowledgement | `TCP_NODELAY` on that connection: a read through the gateway fell from 42 ms to about 0.4 ms |
| F3 | Large results and batches through the PostgreSQL protocol were slow | the relay wrote and flushed every message on its own, one write per row | the relay holds what it writes until the other side has nothing more waiting, or 64 KiB are held; pgx's large result fell from 779 ms to 90 ms |
| F4 | Every simple query and `Parse` cost about 1.2 ms more | routing read the schema configurations from the configuration database for every statement | a snapshot refreshed per interval, ADR-194 (`sgc.gateway.schema-configurations.refresh-interval`, 5 s); psycopg's and pgx's transactions per second rose by about 40% |

One gap was the test's, not the product's: Testcontainers' exposed host ports carry Traefik's traffic to the gateway
through an SSH tunnel, which stalled answers of more than a few kilobytes for about 40 ms at a time (large results took
1 s instead of 0.2 s). The benchmark's Traefik reaches the gateway through the Docker host's gateway instead, as a
deployed Traefik reaches its instances.

## What remains, and who owns it

* **Latency** (default volume, 2026-12-12): a statement through Traefik and the gateway costs about 0.1 ms more than
  direct on the PostgreSQL protocol and about 0.3 ms more with `sgc-jdbc`; `sgc-jdbc`'s transaction adds 0.86 ms to
  its median (1.06 ms against 0.20 ms). The full volume's 2.82 ms against 0.54 ms (2026-12-11) is measured again on the
  production-like profile: `find-where-a-large-results-chunk-waits-and-close-the-gap-to-direct`.
* **Transactions per second on one connection** (about 18% of direct on every path) follow from that latency: direct
  statements take about 0.06 ms, so any extra hop divides the rate. ADR-193 reports them without judging them; the
  throughput of parallel connections is measured by `measure-the-gateways-throughput-against-direct-connections`.
* **Large results and batches** below 70% of direct at the default volume (2026-12-12): `sgc-jdbc`'s large result at
  55% (72 ms against 39 ms; 45% with one fetch at a time), PostgreSQL's driver's through the gateway at 51%, psycopg's
  batches at 57%; every other path is at 70% or more (`sgc-jdbc`'s batches at 82%, pgx's large result at 93%). A chunk
  of `sgc-jdbc` waits about 0.8 ms for the gateway's read from PostgreSQL and about 0.8 ms for its fetch's round trip
  through Traefik; how that time splits is traced on the production-like profile:
  `find-where-a-large-results-chunk-waits-and-close-the-gap-to-direct`.
* **The gateway's resources:** 0.7 to 1.2 cores and up to about 600 MiB of heap (with a 1 GiB heap, before a
  collection) while one client works as fast as it can.
