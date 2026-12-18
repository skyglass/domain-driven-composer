"""Rewind Bank's Python reconciliation script, as write-mode-dispatcher's scenarios run it: one write through the
gateway with psycopg, in autocommit or in a transaction followed by a read in the same session; prints one JSON line."""
import json
import sys

import psycopg

host, port, db, user, password, action, sql = sys.argv[1:8]
result = {}
notices = []
try:
    conninfo = (f"host={host} port={port} dbname={db} user={user} password={password} "
                "sslmode=verify-full sslrootcert=/client/ca.pem")
    with psycopg.connect(conninfo, autocommit=action == "write") as connection:
        connection.add_notice_handler(lambda notice: notices.append(notice.message_primary or ""))
        result["rows"] = connection.execute(sql).rowcount
        if action == "commit-then-read":
            connection.commit()
            rows = connection.execute("SELECT id FROM transfers.transfer WHERE id = %s", (int(sys.argv[8]),))
            result["read"] = [row[0] for row in rows]
            connection.commit()
except Exception as error:  # the scenario reads the refusal
    result["error"] = f"{type(error).__name__}: {error}"
result["notices"] = notices
print(json.dumps(result), flush=True)
