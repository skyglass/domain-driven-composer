// StatementRoundTripIT with pgx v5: the corpus line by line, then the driver features.
package main

import (
	"context"
	"errors"
	"fmt"
	"os"
	"strings"
	"time"

	"github.com/jackc/pgx/v5"
	"github.com/jackc/pgx/v5/pgconn"
)

func report(kind string, name any, value any, err error) {
	var pgError *pgconn.PgError
	if errors.As(err, &pgError) {
		fmt.Println(kind, name, "error", pgError.Code, pgError.Message)
	} else if err != nil {
		fmt.Println(kind, name, "error", strings.ReplaceAll(err.Error(), "\n", " "))
	} else {
		fmt.Println(kind, name, "ok", value)
	}
}

func run(ctx context.Context, connection *pgx.Conn, sql string) (any, error) {
	rows, err := connection.Query(ctx, sql, pgx.QueryExecModeSimpleProtocol)
	if err != nil {
		return nil, err
	}
	var values [][]any
	for rows.Next() {
		row, err := rows.Values()
		if err != nil {
			return nil, err
		}
		values = append(values, row)
	}
	rows.Close()
	if rows.Err() != nil {
		return nil, rows.Err()
	}
	return fmt.Sprintf("%s %v", rows.CommandTag(), values), nil
}

// gatewaySchema declares, lists, and drops a schema with the gateway's statements, prepared as pgx prepares any.
func gatewaySchema(ctx context.Context, connection *pgx.Conn) (any, error) {
	created, err := connection.Exec(ctx, "CREATE GATEWAY SCHEMA rt_go")
	if err != nil {
		return nil, err
	}
	rows, err := connection.Query(ctx, "SHOW GATEWAY SCHEMAS")
	if err != nil {
		return nil, err
	}
	var listed [][]any
	for rows.Next() {
		row, err := rows.Values()
		if err != nil {
			return nil, err
		}
		if row[0] == "rt_go" {
			listed = append(listed, row)
		}
	}
	rows.Close()
	if rows.Err() != nil {
		return nil, rows.Err()
	}
	dropped, err := connection.Exec(ctx, "DROP GATEWAY SCHEMA rt_go")
	if err != nil {
		return nil, err
	}
	return fmt.Sprintf("%s %v %s", created, listed, dropped), nil
}

func main() {
	host, port, db, user, password, root, corpus := os.Args[1], os.Args[2], os.Args[3], os.Args[4], os.Args[5],
		os.Args[6], os.Args[7]
	conninfo := fmt.Sprintf("host=%s port=%s dbname=%s user=%s password=%s sslmode=verify-full sslrootcert=%s "+
		"connect_timeout=10", host, port, db, user, password, root)
	ctx := context.Background()
	connection, err := pgx.Connect(ctx, conninfo)
	if err != nil {
		report("CONNECT", "corpus", nil, err)
		return
	}
	content, _ := os.ReadFile(corpus)
	for number, sql := range strings.Split(string(content), "\n") {
		if strings.TrimSpace(sql) != "" {
			value, err := run(ctx, connection, sql)
			report("LINE", number+1, value, err)
		}
	}
	connection.Close(ctx)

	connection, err = pgx.Connect(ctx, conninfo)
	if err != nil {
		report("CONNECT", "features", nil, err)
		return
	}
	defer connection.Close(ctx)
	connection.Exec(ctx, "DROP TABLE IF EXISTS round_trip_go")
	connection.Exec(ctx, "CREATE TABLE round_trip_go (id int, v text)")
	tag, err := connection.Exec(ctx, "INSERT INTO round_trip_go VALUES ($1, $2)", 1, "a")
	report("FEATURE", "prepared", tag.RowsAffected(), err)
	batch := &pgx.Batch{}
	for number := 0; number < 3; number++ {
		batch.Queue("INSERT INTO round_trip_go VALUES ($1, $2)", number, "b")
	}
	report("FEATURE", "pipeline", 3, connection.SendBatch(ctx, batch).Close())
	copied, err := connection.CopyFrom(ctx, pgx.Identifier{"round_trip_go"}, []string{"id", "v"},
		pgx.CopyFromRows([][]any{{1, "c"}, {2, "c"}, {3, "c"}}))
	report("FEATURE", "copy", copied, err)
	listed, err := gatewaySchema(ctx, connection)
	report("FEATURE", "gateway-schema", listed, err)
	deadline, cancel := context.WithTimeout(ctx, 500*time.Millisecond)
	_, err = connection.Exec(deadline, "SELECT pg_sleep(5)")
	cancel()
	if err != nil && (errors.Is(err, context.DeadlineExceeded) || strings.Contains(err.Error(), "57014")) {
		report("FEATURE", "cancel", "cancelled", nil)
	} else {
		report("FEATURE", "cancel", "not cancelled", err)
	}
	cleanup, err := pgx.Connect(ctx, conninfo)
	if err == nil {
		cleanup.Exec(ctx, "DROP TABLE round_trip_go")
		cleanup.Close(ctx)
	}
	fmt.Println("DONE")
}
