// Logs in to PostgreSQL with OAUTHBEARER through pgx's token callback, once per case of /probe/cases: each line is
// "<case> <token-file> <wait-seconds>". Prints one RESULT line per case: "ok <current_user> <granted> <denied>" or
// "refused <message>"; with a wait, the session stays open that long past login before it runs its statements.
// Every case asks for the role bank_app. Arguments: host port database root-certificate.
package main

import (
	"bufio"
	"context"
	"fmt"
	"os"
	"strconv"
	"strings"
	"sync/atomic"
	"time"

	"github.com/jackc/pgx/v5"
)

func main() {
	host, port, database, root := os.Args[1], os.Args[2], os.Args[3], os.Args[4]
	cases, err := os.Open("/probe/cases")
	if err != nil {
		panic(err)
	}
	defer cases.Close()
	scanner := bufio.NewScanner(cases)
	for scanner.Scan() {
		fields := strings.Fields(scanner.Text())
		if len(fields) != 3 {
			continue
		}
		name, tokenFile := fields[0], fields[1]
		wait, _ := strconv.Atoi(fields[2])
		token, err := os.ReadFile(tokenFile)
		if err != nil {
			panic(err)
		}
		fmt.Println("STEP " + name)
		// The test labels the proxy's next connections when it reads this line from the container's log.
		time.Sleep(500 * time.Millisecond)
		fmt.Println("RESULT " + name + " " + login(host, port, database, root, strings.TrimSpace(string(token)), wait))
	}
}

func login(host, port, database, root, token string, wait int) string {
	ctx, cancel := context.WithTimeout(context.Background(), time.Duration(wait+30)*time.Second)
	defer cancel()
	config, err := pgx.ParseConfig(fmt.Sprintf("host=%s port=%s dbname=%s user=bank_app sslmode=verify-full sslrootcert=%s",
		host, port, database, root))
	if err != nil {
		return "refused " + oneLine(err)
	}
	var calls atomic.Int32
	config.OAuthTokenProvider = func(context.Context) (string, error) {
		calls.Add(1)
		return token, nil
	}
	connection, err := pgx.ConnectConfig(ctx, config)
	if err != nil {
		return "refused " + oneLine(err)
	}
	defer connection.Close(ctx)
	time.Sleep(time.Duration(wait) * time.Second)
	var user string
	if err := connection.QueryRow(ctx, "select current_user").Scan(&user); err != nil {
		return "lost " + oneLine(err)
	}
	return fmt.Sprintf("ok %s %s %s calls=%d", user, query(ctx, connection, "select count(*) from granted"),
		query(ctx, connection, "select count(*) from withheld"), calls.Load())
}

func query(ctx context.Context, connection *pgx.Conn, sql string) string {
	var count int
	if err := connection.QueryRow(ctx, sql).Scan(&count); err != nil {
		if strings.Contains(err.Error(), "permission denied") {
			return "denied"
		}
		return "error"
	}
	return "read"
}

func oneLine(err error) string {
	return strings.ReplaceAll(err.Error(), "\n", " ")
}
