"""The psycopg device-flow case of PostgresqlOpenidLoginProbeIT: logs in with the connection string of its argument,
whose OAuth settings make libpq run the device flow, and prints the same lines as device.sql under psql."""
import sys

import psycopg

with psycopg.connect(sys.argv[1], autocommit=True) as connection:
    print("user", connection.execute("select current_user").fetchone()[0])
    print("read", connection.execute("select count(*) from granted").fetchone()[0])
    try:
        connection.execute("select count(*) from withheld")
        print("withheld read")
    except psycopg.errors.InsufficientPrivilege as error:
        print("ERROR:", str(error).strip())
