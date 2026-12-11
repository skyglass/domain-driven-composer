# What ddc-jdbc Costs Against PostgreSQL's Driver

What a client pays for going through the gateway, measured with Rewind Bank's data on 2026-12-11
(`benchmark-ddc-jdbc-against-postgresqls-driver-with-rewind-bank-data`), by the method of ADR-193
(`dsn~benchmark-a-client-against-its-direct-baseline~1`). The benchmark found four defects; the results below are after
their fixes, and the gaps that remain have an owner.

## How it was measured

`DdcJdbcBenchmarkIT` (tags `Benchmark` and `ReverseProxy`, on demand; about 2 minutes at the default volume) creates
Rewind Bank's tables in a schema of its own (`bench_bank`: accounts, transfers, card feed) and runs the same workload on
seven paths:

| Path | Client | Route |
|---|---|---|
| `java-direct` | PostgreSQL's JDBC driver | PostgreSQL |
| `java-gateway-postgresql` | PostgreSQL's JDBC driver | Traefik (TLS passed through), the gateway's PostgreSQL protocol, PostgreSQL |
| `java-ddc-jdbc` | `ddc-jdbc` | Traefik, the gateway's WebSocket protocol, PostgreSQL |
| `psycopg-direct`, `psycopg-gateway` | psycopg 3 in `python:3.12-slim` | PostgreSQL, or Traefik and the gateway's PostgreSQL protocol |
| `pgx-direct`, `pgx-gateway` | pgx v5 in `golang:1.25` | the same |

One repeat is 2000 single-row reads, 500 single-row writes, 300 transactions that book a transfer (two updates and an
insert), 10 batches of 1000 card feed rows, and a large result of the transfers fetched in chunks of 1000 (pgx reads it
in one stream). Each path warms up with a quarter of it, then repeats it three times; the table gives the median and
the range. The gateway runs in a process of its own (heap 1 GiB), so its CPU and heap are its own; every client logs in
with the same role over TLS with `verify-full`. Options: `-Dbenchmark.volume=full` (1 000 000 accounts, 10 000 000
transfers, a large result of 1 000 000 rows), `-Dbenchmark.repeats`, `-Dbenchmark.paths`, `-Dbenchmark.fetchSize`,
and `-Dbenchmark.profile=true` for a flight recording of the gateway. Its report is
`ddc-gateway/target/ddc-jdbc-benchmark/results.md`.

Java 25.0.5.1, Linux 7.3.4 (Fedora 44), 14 cores, PostgreSQL 18.7 (`postgres:18`, defaults), PostgreSQL's JDBC
driver 42.7.14, `ddc-jdbc` 0.1.1, Traefik v3, all on one machine.

## Results at the default volume

10 000 accounts and 100 000 transfers; latencies in ms, throughput per second.

| Metric | java-direct | java-gateway-postgresql | java-ddc-jdbc | psycopg-direct | psycopg-gateway | pgx-direct | pgx-gateway |
|---|---|---|---|---|---|---|---|
| read.p50 | 0.09 (0.06–0.11) | 0.43 (0.37–0.47) | 0.88 (0.51–1.35) | 0.06 (0.06–0.06) | 0.30 (0.29–0.31) | 0.05 (0.04–0.05) | 0.23 (0.22–0.25) |
| read.p95 | 0.18 (0.11–0.23) | 0.76 (0.56–0.76) | 1.34 (0.70–2.13) | 0.11 (0.11–0.11) | 0.49 (0.45–0.49) | 0.09 (0.08–0.10) | 0.37 (0.36–0.41) |
| read.p99 | 0.24 (0.16–0.35) | 0.97 (0.72–1.49) | 1.62 (0.83–2.71) | 0.17 (0.16–0.17) | 0.56 (0.52–0.62) | 0.13 (0.12–0.13) | 0.45 (0.44–0.52) |
| write.p50 | 0.09 (0.07–0.10) | 0.38 (0.32–0.46) | 0.68 (0.52–1.37) | 0.04 (0.04–0.07) | 0.32 (0.28–0.32) | 0.06 (0.06–0.06) | 0.23 (0.22–0.28) |
| write.p95 | 0.20 (0.13–0.23) | 0.64 (0.50–0.78) | 0.92 (0.76–2.07) | 0.11 (0.09–0.13) | 0.47 (0.47–0.47) | 0.11 (0.10–0.12) | 0.41 (0.38–0.46) |
| write.p99 | 0.25 (0.19–0.28) | 0.88 (0.58–1.16) | 1.06 (0.92–2.62) | 0.17 (0.16–0.19) | 0.56 (0.54–0.59) | 0.15 (0.14–0.15) | 0.51 (0.46–0.56) |
| transaction.p50 | 0.39 (0.33–0.54) | 2.17 (1.63–2.60) | 2.18 (1.67–3.25) | 0.33 (0.33–0.36) | 1.82 (1.61–1.88) | 0.26 (0.26–0.33) | 1.43 (1.43–1.65) |
| transaction.p99 | 0.73 (0.61–1.09) | 3.64 (2.67–15.11) | 3.00 (2.45–5.64) | 0.60 (0.53–0.70) | 3.07 (2.70–3.48) | 0.49 (0.48–0.55) | 2.74 (2.34–2.76) |
| transactions-per-second | 2506 (1829–2971) | 453 (310–607) | 460 (299–598) | 2971 (2621–3249) | 536 (524–606) | 3633 (2852–3658) | 662 (590–673) |
| batch-rows-per-second | 97407 (69535–135711) | 62788 (62066–66795) | 66449 (49062–80714) | 79516 (64691–88188) | 39082 (38347–43410) | 120424 (104414–138516) | 98105 (84711–111159) |
| large-result.ms | 106 (77.32–127) | 175 (149–179) | 351 (325–504) | 163 (151–166) | 303 (286–332) | 40.91 (38.27–41.06) | 46.38 (44.03–56.27) |
| gateway.cpu-cores | 0.07 (0.07–0.32) | 0.78 (0.67–1.35) | 1.14 (0.63–1.36) | 0.02 (0.02–0.02) | 0.68 (0.68–0.68) | 0.02 (0.02–0.02) | 0.76 (0.76–0.76) |
| gateway.heap-mib | 65.52 (64.52–65.52) | 214 (156–273) | 579 (456–619) | 458 (458–458) | 598 (598–598) | 165 (165–165) | 362 (362–362) |

## Results at the full volume

1 000 000 accounts and 10 000 000 transfers; the large result has 1 000 000 rows. The run took 2 min 18 s after the
data was loaded.

| Metric | java-direct | java-gateway-postgresql | java-ddc-jdbc | psycopg-direct | psycopg-gateway | pgx-direct | pgx-gateway |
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
| F1 | Reading a `timestamptz` column through the gateway failed (`Cannot convert the column of type TIMESTAMPTZ to LocalDateTime`) | PostgreSQL's driver reports `timestamptz` and `timetz` as `TIMESTAMP` and `TIME` and refuses them as local values (DB-9) | the provider reads its zoned type names with their offset; `ddc-jdbc` answers `getString` as PostgreSQL's driver does; both types are in the conformance corpus |
| F2 | Every statement through the gateway's PostgreSQL protocol took 42 ms longer, on all three clients (8 transactions per second) | the gateway's connection to PostgreSQL left Nagle's algorithm on, so each small message waited for PostgreSQL's delayed acknowledgement | `TCP_NODELAY` on that connection: a read through the gateway fell from 42 ms to about 0.4 ms |
| F3 | Large results and batches through the PostgreSQL protocol were slow | the relay wrote and flushed every message on its own, one write per row | the relay holds what it writes until the other side has nothing more waiting, or 64 KiB are held; pgx's large result fell from 779 ms to 90 ms |
| F4 | Every simple query and `Parse` cost about 1.2 ms more | routing read the schema configurations from the configuration database for every statement | a snapshot refreshed per interval, ADR-194 (`ddc.gateway.schema-configurations.refresh-interval`, 5 s); psycopg's and pgx's transactions per second rose by about 40% |

One gap was the test's, not the product's: Testcontainers' exposed host ports carry Traefik's traffic to the gateway
through an SSH tunnel, which stalled answers of more than a few kilobytes for about 40 ms at a time (large results took
1 s instead of 0.2 s). The benchmark's Traefik reaches the gateway through the Docker host's gateway instead, as a
deployed Traefik reaches its instances.

## What remains, and who owns it

* **Latency:** a statement through Traefik and the gateway costs about 0.2 to 0.35 ms more than direct (PostgreSQL
  protocol), about 0.6 to 0.8 ms more with `ddc-jdbc`. Only `ddc-jdbc`'s transaction at the full volume adds more than
  2 ms to its median (2.82 ms against 0.54 ms, a spread of 1.90 to 2.95 ms; 1.79 ms more at the default volume):
  `bring-large-results-and-batches-through-the-gateway-close-to-the-direct-baseline`.
* **Transactions per second on one connection** (about 18% of direct on every path) follow from that latency: direct
  statements take about 0.06 ms, so any extra hop divides the rate. ADR-193 reports them without judging them; the
  throughput of parallel connections is measured by `measure-the-gateways-throughput-against-direct-connections`.
* **Large results and batches** below 70% of direct (at the default volume `ddc-jdbc`'s large result at 30%,
  PostgreSQL's driver's at 61%, psycopg's at 54%, batches at 49% to 68%; at the full volume `ddc-jdbc`'s large result
  at 28% and its batches at 43%): `bring-large-results-and-batches-through-the-gateway-close-to-the-direct-baseline`.
* **The gateway's resources:** 0.7 to 1.2 cores and up to about 600 MiB of heap (with a 1 GiB heap, before a
  collection) while one client works as fast as it can.
