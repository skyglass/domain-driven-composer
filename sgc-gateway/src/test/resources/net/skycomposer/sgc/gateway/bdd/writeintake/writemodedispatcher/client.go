// Rewind Bank's Go settlement tool, as write-mode-dispatcher's scenarios run it: one write through the gateway with
// pgx, in autocommit or in a transaction followed by a read in the same session; prints one JSON line.
package main

import (
	"context"
	"encoding/json"
	"fmt"
	"os"
	"strconv"

	"github.com/jackc/pgx/v5"
	"github.com/jackc/pgx/v5/pgconn"
)

func main() {
	args := os.Args[1:]
	result := map[string]any{}
	notices := []string{}
	ctx := context.Background()
	config, err := pgx.ParseConfig(fmt.Sprintf(
		"host=%s port=%s dbname=%s user=%s password=%s sslmode=verify-full sslrootcert=/client/ca.pem",
		args[0], args[1], args[2], args[3], args[4]))
	if err == nil {
		config.OnNotice = func(_ *pgconn.PgConn, notice *pgconn.Notice) {
			notices = append(notices, notice.Message)
		}
		var connection *pgx.Conn
		connection, err = pgx.ConnectConfig(ctx, config)
		if err == nil {
			defer connection.Close(ctx)
			err = run(ctx, connection, args, result)
		}
	}
	if err != nil {
		result["error"] = err.Error()
	}
	result["notices"] = notices
	out, _ := json.Marshal(result)
	fmt.Println(string(out))
}

func run(ctx context.Context, connection *pgx.Conn, args []string, result map[string]any) error {
	action, sql := args[5], args[6]
	if action == "write" {
		tag, err := connection.Exec(ctx, sql)
		if err != nil {
			return err
		}
		result["rows"] = tag.RowsAffected()
		return nil
	}
	transaction, err := connection.Begin(ctx)
	if err != nil {
		return err
	}
	tag, err := transaction.Exec(ctx, sql)
	if err != nil {
		return err
	}
	result["rows"] = tag.RowsAffected()
	if err = transaction.Commit(ctx); err != nil {
		return err
	}
	id, err := strconv.Atoi(args[7])
	if err != nil {
		return err
	}
	rows, err := connection.Query(ctx, "SELECT id FROM transfers.transfer WHERE id = $1", id)
	if err != nil {
		return err
	}
	read := []int{}
	for rows.Next() {
		var value int
		if err = rows.Scan(&value); err != nil {
			return err
		}
		read = append(read, value)
	}
	result["read"] = read
	return rows.Err()
}
