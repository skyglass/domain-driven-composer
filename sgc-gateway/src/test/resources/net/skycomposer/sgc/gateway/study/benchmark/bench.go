// Rewind Bank's benchmark workload for pgx, the same as BenchmarkWorkload's (ADR-193). It prints "REPEAT <n>" before
// each repeat and "RESULT <metric> <value>" for each metric, after a warm-up of a quarter of the work.
package main

import (
	"context"
	"fmt"
	"math/rand"
	"os"
	"sort"
	"strconv"
	"time"

	"github.com/jackc/pgx/v5"
)

const (
	read   = "SELECT owner, balance::text FROM bench_bank.account_state WHERE account_id = $1"
	write  = "INSERT INTO bench_bank.transfer (from_account, to_account, amount) VALUES ($1, $2, $3::numeric)"
	debit  = "UPDATE bench_bank.account_state SET balance = balance - $1::numeric WHERE account_id = $2"
	credit = "UPDATE bench_bank.account_state SET balance = balance + $1::numeric WHERE account_id = $2"
	feed   = "INSERT INTO bench_bank.card_feed (account_id, merchant, amount) VALUES ($1, $2, $3::numeric)"
	large  = "SELECT transfer_id, from_account, to_account, amount::text, booked_at FROM bench_bank.transfer " +
		"WHERE transfer_id <= $1 ORDER BY transfer_id"
)

var (
	accounts int
	rng      *rand.Rand
	ctx      = context.Background()
)

func account() int64 { return int64(1 + rng.Intn(accounts)) }

func amount() string { return fmt.Sprintf("%.2f", float64(1+rng.Intn(9000))/100) }

func millis(start time.Time) float64 { return float64(time.Since(start).Nanoseconds()) / 1e6 }

func percentile(values []float64, percent int) float64 {
	ordered := append([]float64(nil), values...)
	sort.Float64s(ordered)
	rank := (percent*len(ordered) + 99) / 100
	if rank < 1 {
		rank = 1
	}
	return ordered[rank-1]
}

func must(err error) {
	if err != nil {
		fmt.Println("ERROR", err)
		os.Exit(1)
	}
}

func timed(count int, work func()) []float64 {
	latencies := make([]float64, 0, count)
	for i := 0; i < count; i++ {
		start := time.Now()
		work()
		latencies = append(latencies, millis(start))
	}
	return latencies
}

type metric struct {
	name  string
	value float64
}

func run(conn *pgx.Conn, reads, writes, transactions, batches, batchSize int, rows int64) []metric {
	var metrics []metric
	readOne := func() {
		var owner, balance string
		must(conn.QueryRow(ctx, read, account()).Scan(&owner, &balance))
	}
	writeOne := func() {
		_, err := conn.Exec(ctx, write, account(), account(), amount())
		must(err)
	}
	for _, kind := range []struct {
		name  string
		count int
		work  func()
	}{{"read", reads, readOne}, {"write", writes, writeOne}} {
		latencies := timed(kind.count, kind.work)
		for _, percent := range []int{50, 95, 99} {
			metrics = append(metrics, metric{fmt.Sprintf("%s.p%d", kind.name, percent), percentile(latencies, percent)})
		}
	}
	latencies := timed(transactions, func() {
		source, target, value := account(), account(), amount()
		tx, err := conn.Begin(ctx)
		must(err)
		_, err = tx.Exec(ctx, debit, value, source)
		must(err)
		_, err = tx.Exec(ctx, credit, value, target)
		must(err)
		_, err = tx.Exec(ctx, write, source, target, value)
		must(err)
		must(tx.Commit(ctx))
	})
	total := 0.0
	for _, latency := range latencies {
		total += latency
	}
	metrics = append(metrics, metric{"transaction.p50", percentile(latencies, 50)},
		metric{"transaction.p99", percentile(latencies, 99)},
		metric{"transactions-per-second", float64(len(latencies)) / (total / 1000)})
	start := time.Now()
	for b := 0; b < batches; b++ {
		batch := &pgx.Batch{}
		for row := 0; row < batchSize; row++ {
			batch.Queue(feed, account(), fmt.Sprintf("merchant-%d", row%50), amount())
		}
		must(conn.SendBatch(ctx, batch).Close())
	}
	metrics = append(metrics, metric{"batch-rows-per-second", float64(batches*batchSize) / (millis(start) / 1000)})
	start = time.Now()
	tx, err := conn.Begin(ctx)
	must(err)
	result, err := tx.Query(ctx, large, rows)
	must(err)
	var readRows int64
	for result.Next() {
		var id, from, to int64
		var value string
		var booked time.Time
		must(result.Scan(&id, &from, &to, &value, &booked))
		readRows++
	}
	must(result.Err())
	must(tx.Commit(ctx))
	if readRows != rows {
		fmt.Printf("ERROR the large result had %d rows, not %d\n", readRows, rows)
		os.Exit(1)
	}
	return append(metrics, metric{"large-result.ms", millis(start)})
}

func main() {
	host, port, database, user, password, root := os.Args[1], os.Args[2], os.Args[3], os.Args[4], os.Args[5], os.Args[6]
	accounts, _ = strconv.Atoi(os.Args[7])
	largeRows, _ := strconv.ParseInt(os.Args[8], 10, 64)
	repeats, _ := strconv.Atoi(os.Args[9])
	seed, _ := strconv.ParseInt(os.Args[10], 10, 64)
	rng = rand.New(rand.NewSource(seed))
	conn, err := pgx.Connect(ctx, fmt.Sprintf("host=%s port=%s dbname=%s user=%s password=%s sslmode=verify-full sslrootcert=%s",
		host, port, database, user, password, root))
	must(err)
	defer conn.Close(ctx)
	run(conn, 500, 125, 75, 2, 1000, largeRows/4)
	for repeat := 1; repeat <= repeats; repeat++ {
		fmt.Printf("REPEAT %d\n", repeat)
		for _, m := range run(conn, 2000, 500, 300, 10, 1000, largeRows) {
			fmt.Printf("RESULT %s %v\n", m.name, m.value)
		}
	}
}
