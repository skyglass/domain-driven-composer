# Rewind Bank's benchmark workload for psycopg, the same as BenchmarkWorkload's (ADR-193). It prints "REPEAT <n>" before
# each repeat and "RESULT <metric> <value>" for each metric, after a warm-up of a quarter of the work.
import random
import sys
import time
from decimal import Decimal

import psycopg

host, port, database, user, password, root, accounts, large_rows, repeats, seed = sys.argv[1:11]
accounts, large_rows, repeats = int(accounts), int(large_rows), int(repeats)
rng = random.Random(int(seed))

READ = "SELECT owner, balance FROM bench_bank.account_state WHERE account_id = %s"
WRITE = "INSERT INTO bench_bank.transfer (from_account, to_account, amount) VALUES (%s, %s, %s)"
DEBIT = "UPDATE bench_bank.account_state SET balance = balance - %s WHERE account_id = %s"
CREDIT = "UPDATE bench_bank.account_state SET balance = balance + %s WHERE account_id = %s"
FEED = "INSERT INTO bench_bank.card_feed (account_id, merchant, amount) VALUES (%s, %s, %s)"
LARGE = ("SELECT transfer_id, from_account, to_account, amount, booked_at FROM bench_bank.transfer "
         "WHERE transfer_id <= %s ORDER BY transfer_id")


def account():
    return 1 + rng.randrange(accounts)


def amount():
    return Decimal(1 + rng.randrange(9000)).scaleb(-2)


def millis(start):
    return (time.perf_counter_ns() - start) / 1e6


def percentile(values, percent):
    ordered = sorted(values)
    rank = -(-percent * len(ordered) // 100)
    return ordered[min(max(rank - 1, 0), len(ordered) - 1)]


def timed(count, work):
    latencies = []
    for _ in range(count):
        start = time.perf_counter_ns()
        work()
        latencies.append(millis(start))
    return latencies


def run(connection, reads, writes, transactions, batches, batch_size, rows):
    metrics = {}
    cursor = connection.cursor()

    def read():
        cursor.execute(READ, (account(),))
        cursor.fetchall()

    def write():
        cursor.execute(WRITE, (account(), account(), amount()))

    def transaction():
        source, target, value = account(), account(), amount()
        with connection.transaction():
            cursor.execute(DEBIT, (value, source))
            cursor.execute(CREDIT, (value, target))
            cursor.execute(WRITE, (source, target, value))

    for name, count, work in (("read", reads, read), ("write", writes, write)):
        latencies = timed(count, work)
        for percent in (50, 95, 99):
            metrics[f"{name}.p{percent}"] = percentile(latencies, percent)
    latencies = timed(transactions, transaction)
    metrics["transaction.p50"] = percentile(latencies, 50)
    metrics["transaction.p99"] = percentile(latencies, 99)
    metrics["transactions-per-second"] = len(latencies) / (sum(latencies) / 1000)
    start = time.perf_counter_ns()
    for _ in range(batches):
        cursor.executemany(FEED, [(account(), f"merchant-{row % 50}", amount()) for row in range(batch_size)])
    metrics["batch-rows-per-second"] = batches * batch_size / (millis(start) / 1000)
    start = time.perf_counter_ns()
    read_rows = 0
    with connection.transaction():
        with connection.cursor(name="large") as large:
            large.itersize = 1000
            large.execute(LARGE, (rows,))
            for _ in large:
                read_rows += 1
    if read_rows != rows:
        raise SystemExit(f"The large result had {read_rows} rows, not {rows}")
    metrics["large-result.ms"] = millis(start)
    return metrics


conninfo = f"host={host} port={port} dbname={database} user={user} password={password} sslmode=verify-full sslrootcert={root}"
with psycopg.connect(conninfo, autocommit=True) as connection:
    run(connection, 500, 125, 75, 2, 1000, large_rows // 4)
    for repeat in range(1, repeats + 1):
        print(f"REPEAT {repeat}", flush=True)
        for metric, value in run(connection, 2000, 500, 300, 10, 1000, large_rows).items():
            print(f"RESULT {metric} {value}", flush=True)
