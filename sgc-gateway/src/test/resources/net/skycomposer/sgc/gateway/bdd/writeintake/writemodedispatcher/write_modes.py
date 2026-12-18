"""Write synchronously and asynchronously through the gateway with psycopg 3."""
import os

import psycopg
from psycopg.rows import dict_row

transfer = int(os.environ.get("TRANSFER_ID", "1001"))
key = os.environ.get("TRANSFER_KEY", f"transfer-{transfer + 1}")
conninfo = (f"host={os.environ['SGC_HOST']} port={os.environ.get('SGC_PORT', '5432')} dbname=rewind-bank "
            f"user={os.environ['SGC_USER']} password={os.environ['SGC_PASSWORD']} "
            f"sslmode=verify-full sslrootcert={os.environ['SGC_CA']} channel_binding=disable")

with psycopg.connect(conninfo, autocommit=True, row_factory=dict_row) as connection:
    notices = []
    connection.add_notice_handler(lambda notice: notices.append(notice.message_primary))

    written = connection.execute(
        f"/* sgc: sync */ INSERT INTO transfers.transfer (id, amount) VALUES ({transfer}, 10)")
    print(f"synchronous: {written.rowcount} row")

    written = connection.execute(
        f"/* sgc: async key='{key}' */ INSERT INTO transfers.transfer (id, amount) VALUES ({transfer + 1}, 10)")
    print(f"asynchronous: {written.rowcount} rows, {notices[-1]}")

    outcome = connection.execute(f"SHOW GATEWAY OUTCOME '{key}' WAIT '10 s'").fetchone()
    print(f"outcome: {outcome['state']}")
