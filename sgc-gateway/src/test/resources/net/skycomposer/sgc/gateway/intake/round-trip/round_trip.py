"""StatementRoundTripIT with psycopg 3 (libpq): the corpus line by line, then the driver features."""
import sys
import threading

import psycopg

host, port, db, user, password, root, corpus = sys.argv[1:8]
conninfo = (f"host={host} port={port} dbname={db} user={user} password={password} "
            f"sslmode=verify-full sslrootcert={root} connect_timeout=10")


def report(kind, name, action):
    try:
        print(kind, name, "ok", action(), flush=True)
    except psycopg.Error as error:
        print(kind, name, "error", error.sqlstate, error.diag.message_primary, flush=True)


def run(connection, sql):
    cursor = connection.execute(sql)
    return f"{cursor.statusmessage} {cursor.fetchall() if cursor.description else []}"


with psycopg.connect(conninfo, autocommit=True) as connection:
    for number, sql in enumerate(open(corpus).read().splitlines(), 1):
        if sql.strip():
            report("LINE", number, lambda: run(connection, sql))

with psycopg.connect(conninfo, autocommit=True) as connection:
    connection.execute("DROP TABLE IF EXISTS round_trip_py; CREATE TABLE round_trip_py (id int, v text)")
    report("FEATURE", "prepared", lambda: connection.execute("INSERT INTO round_trip_py VALUES (%s, %s)", (1, "a"),
                                                             prepare=True).rowcount)

    def pipeline():
        with connection.pipeline():
            for number in range(3):
                connection.execute("INSERT INTO round_trip_py VALUES (%s, %s)", (number, "b"))
        return 3

    report("FEATURE", "pipeline", pipeline)

    def copy():
        with connection.cursor().copy("COPY round_trip_py (id, v) FROM STDIN") as rows:
            for number in range(3):
                rows.write_row((number, "c"))
        return connection.execute("SELECT count(*) FROM round_trip_py").fetchone()[0]

    report("FEATURE", "copy", copy)

    def gateway_schema():
        try:
            connection.execute("CREATE GATEWAY SCHEMA rt_py")
            raise AssertionError("CREATE GATEWAY SCHEMA was not refused")
        except psycopg.errors.FeatureNotSupported as refused:
            listed = connection.execute("SHOW GATEWAY SCHEMAS").fetchall()
            return f"{refused} {len(listed)} listed"

    report("FEATURE", "gateway-schema", gateway_schema)

    def cancel():
        threading.Timer(0.5, connection.cancel_safe).start()
        try:
            connection.execute("SELECT pg_sleep(5)")
            return "not cancelled"
        except psycopg.errors.QueryCanceled:
            return "cancelled"

    report("FEATURE", "cancel", cancel)
    connection.execute("DROP TABLE round_trip_py")
print("DONE", flush=True)
