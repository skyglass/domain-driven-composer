"""The driver probe's steps with psycopg 3 (libpq) against the recording proxy (probe-which-protocol-postgresql-drivers-speak)."""
import sys
import threading
import time

import psycopg

host, port, db, user, password, root = sys.argv[1:7]
base = f"host={host} port={port} dbname={db} user={user} password={password} connect_timeout=10"


def step(name):
    print("STEP", name, flush=True)
    time.sleep(0.5)


def result(name, action):
    try:
        print("RESULT", name, "ok", action(), flush=True)
    except Exception as error:  # the probe records every refusal
        print("RESULT", name, "error", type(error).__name__, str(error).replace("\n", " ")[:300], flush=True)


def query(conninfo, sql="SELECT 1"):
    with psycopg.connect(conninfo) as connection:
        return connection.execute(sql).fetchone()[0]


keywords = [option.keyword.decode() for option in psycopg.pq.Conninfo.get_defaults()]
print("VERSION psycopg", psycopg.__version__, "libpq", psycopg.pq.version(), flush=True)
print("OAUTH", "offered (oauth_issuer, oauth_client_id)" if "oauth_issuer" in keywords else "not offered", flush=True)
step("require")
result("require", lambda: query(base + " sslmode=require"))
step("verify-full-untrusted")
result("verify-full-untrusted", lambda: query(base + " sslmode=verify-full sslrootcert=system"))
step("verify-full")
result("verify-full", lambda: query(base + f" sslmode=verify-full sslrootcert={root}"))
step("direct-tls")
result("direct-tls", lambda: query(base + f" sslmode=verify-full sslrootcert={root} sslnegotiation=direct"))
step("channel-binding-require")
result("channel-binding-require", lambda: query(base + " sslmode=require channel_binding=require"))
step("channel-binding-disable")
result("channel-binding-disable", lambda: query(base + " sslmode=require channel_binding=disable"))
step("session")
try:
    connection = psycopg.connect(base + " sslmode=require channel_binding=disable", autocommit=True)
except Exception as error:
    print("RESULT session error", type(error).__name__, str(error).replace("\n", " ")[:300], flush=True)
    sys.exit(0)
result("simple", lambda: connection.execute("DROP TABLE IF EXISTS probe_psycopg; CREATE TABLE probe_psycopg (id int, v text)") and "created")
result("extended", lambda: connection.execute("INSERT INTO probe_psycopg VALUES (%s, %s)", (1, "a"), prepare=True).rowcount)


def batch():
    with connection.pipeline():
        for number in range(3):
            connection.execute("INSERT INTO probe_psycopg VALUES (%s, %s)", (number, "b"))
    return "3 rows in a pipeline"


result("batch", batch)


def copy():
    with connection.cursor().copy("COPY probe_psycopg (id, v) FROM STDIN") as rows:
        for number in range(3):
            rows.write_row((number, "c"))
    return "3 rows"


result("copy", copy)


def cancel():
    threading.Timer(0.5, connection.cancel_safe).start()
    connection.execute("SELECT pg_sleep(5)")
    return "not cancelled"


result("cancel", cancel)
time.sleep(6)
result("after-idle", lambda: connection.execute("SELECT 1").fetchone()[0])
print("DROP-NOW", flush=True)
time.sleep(2)
result("after-drop", lambda: connection.execute("SELECT 1").fetchone()[0])
result("reconnect", lambda: query(base + " sslmode=require channel_binding=disable"))
print("DONE", flush=True)
