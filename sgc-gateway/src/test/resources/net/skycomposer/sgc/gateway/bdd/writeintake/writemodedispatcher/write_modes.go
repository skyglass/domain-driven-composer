// Write synchronously and asynchronously through the gateway with pgx v5.
package main

import (
	"context"
	"fmt"
	"os"
	"strconv"

	"github.com/jackc/pgx/v5"
	"github.com/jackc/pgx/v5/pgconn"
)

func main() {
	ctx := context.Background()
	transfer, _ := strconv.Atoi(env("TRANSFER_ID", "1001"))
	key := env("TRANSFER_KEY", fmt.Sprintf("transfer-%d", transfer+1))
	config, err := pgx.ParseConfig(fmt.Sprintf(
		"host=%s port=%s dbname=rewind-bank user=%s password=%s sslmode=verify-full sslrootcert=%s "+
			"channel_binding=disable",
		os.Getenv("SGC_HOST"), env("SGC_PORT", "5432"), os.Getenv("SGC_USER"), os.Getenv("SGC_PASSWORD"),
		os.Getenv("SGC_CA")))
	check(err)
	var notice string
	config.OnNotice = func(_ *pgconn.PgConn, received *pgconn.Notice) { notice = received.Message }
	connection, err := pgx.ConnectConfig(ctx, config)
	check(err)
	defer connection.Close(ctx)

	written, err := connection.Exec(ctx, fmt.Sprintf(
		"/* sgc: sync */ INSERT INTO transfers.transfer (id, amount) VALUES (%d, 10)", transfer))
	check(err)
	fmt.Printf("synchronous: %d row\n", written.RowsAffected())

	written, err = connection.Exec(ctx, fmt.Sprintf(
		"/* sgc: async key='%s' */ INSERT INTO transfers.transfer (id, amount) VALUES (%d, 10)", key, transfer+1))
	check(err)
	fmt.Printf("asynchronous: %d rows, %s\n", written.RowsAffected(), notice)

	rows, err := connection.Query(ctx, fmt.Sprintf("SHOW GATEWAY OUTCOME '%s' WAIT '10 s'", key))
	check(err)
	outcome, err := pgx.CollectOneRow(rows, pgx.RowToMap)
	check(err)
	fmt.Printf("outcome: %s\n", outcome["state"])
}

func env(name, otherwise string) string {
	if value, found := os.LookupEnv(name); found {
		return value
	}
	return otherwise
}

func check(err error) {
	if err != nil {
		fmt.Println("error:", err)
		os.Exit(1)
	}
}
