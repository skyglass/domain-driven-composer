// The driver probe's steps with pgx v5 against the recording proxy (probe-which-protocol-postgresql-drivers-speak).
package main

import (
	"context"
	"fmt"
	"os"
	"runtime/debug"
	"strings"
	"time"

	"github.com/jackc/pgx/v5"
)

var base string

func step(name string) {
	fmt.Println("STEP", name)
	time.Sleep(500 * time.Millisecond)
}

func result(name string, action func() (any, error)) {
	value, err := action()
	if err != nil {
		text := strings.ReplaceAll(err.Error(), "\n", " ")
		if len(text) > 300 {
			text = text[:300]
		}
		fmt.Println("RESULT", name, "error", fmt.Sprintf("%T", err), text)
		return
	}
	fmt.Println("RESULT", name, "ok", value)
}

func query(options string) (any, error) {
	ctx := context.Background()
	connection, err := pgx.Connect(ctx, base+" "+options)
	if err != nil {
		return nil, err
	}
	defer connection.Close(ctx)
	var one int
	err = connection.QueryRow(ctx, "SELECT 1").Scan(&one)
	return one, err
}

func main() {
	host, port, db, user, password, root := os.Args[1], os.Args[2], os.Args[3], os.Args[4], os.Args[5], os.Args[6]
	base = fmt.Sprintf("host=%s port=%s dbname=%s user=%s password=%s connect_timeout=10", host, port, db, user, password)
	if info, ok := debug.ReadBuildInfo(); ok {
		for _, module := range info.Deps {
			if module.Path == "github.com/jackc/pgx/v5" {
				fmt.Println("VERSION pgx", module.Version, info.GoVersion)
			}
		}
	}
	step("require")
	result("require", func() (any, error) { return query("sslmode=require") })
	step("verify-full-untrusted")
	result("verify-full-untrusted", func() (any, error) { return query("sslmode=verify-full") })
	step("verify-full")
	result("verify-full", func() (any, error) { return query("sslmode=verify-full sslrootcert=" + root) })
	step("direct-tls")
	result("direct-tls", func() (any, error) {
		return query("sslmode=verify-full sslrootcert=" + root + " sslnegotiation=direct")
	})
	step("channel-binding-require")
	result("channel-binding-require", func() (any, error) { return query("sslmode=require channel_binding=require") })
	step("channel-binding-disable")
	result("channel-binding-disable", func() (any, error) { return query("sslmode=require channel_binding=disable") })
	step("session")
	ctx := context.Background()
	connection, err := pgx.Connect(ctx, base+" sslmode=require channel_binding=disable")
	if err != nil {
		fmt.Println("RESULT session error", err)
		return
	}
	result("simple", func() (any, error) {
		_, err := connection.Exec(ctx, "DROP TABLE IF EXISTS probe_pgx; CREATE TABLE probe_pgx (id int, v text)",
			pgx.QueryExecModeSimpleProtocol)
		return "created", err
	})
	result("extended", func() (any, error) {
		tag, err := connection.Exec(ctx, "INSERT INTO probe_pgx VALUES ($1, $2)", 1, "a")
		return tag.RowsAffected(), err
	})
	result("batch", func() (any, error) {
		batch := &pgx.Batch{}
		for number := 0; number < 3; number++ {
			batch.Queue("INSERT INTO probe_pgx VALUES ($1, $2)", number, "b")
		}
		return "3 rows in a batch", connection.SendBatch(ctx, batch).Close()
	})
	result("copy", func() (any, error) {
		return connection.CopyFrom(ctx, pgx.Identifier{"probe_pgx"}, []string{"id", "v"},
			pgx.CopyFromRows([][]any{{1, "c"}, {2, "c"}, {3, "c"}}))
	})
	result("cancel", func() (any, error) {
		cancelled, stop := context.WithTimeout(ctx, 500*time.Millisecond)
		defer stop()
		_, err := connection.Exec(cancelled, "SELECT pg_sleep(5)")
		return "not cancelled", err
	})
	if connection.IsClosed() {
		connection, _ = pgx.Connect(ctx, base+" sslmode=require channel_binding=disable")
		fmt.Println("NOTE pgx closed the connection on the cancel and the probe opened a new one")
	}
	time.Sleep(6 * time.Second)
	result("after-idle", func() (any, error) {
		var one int
		return one, connection.QueryRow(ctx, "SELECT 1").Scan(&one)
	})
	fmt.Println("DROP-NOW")
	time.Sleep(2 * time.Second)
	result("after-drop", func() (any, error) {
		var one int
		return one, connection.QueryRow(ctx, "SELECT 1").Scan(&one)
	})
	result("reconnect", func() (any, error) { return query("sslmode=require channel_binding=disable") })
	fmt.Println("DONE")
}
