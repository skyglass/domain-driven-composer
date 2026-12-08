#!/bin/sh
# The driver probe's steps with psql (libpq) against the recording proxy (probe-which-protocol-postgresql-drivers-speak).
# psql opens one connection per command, so idle and dropped connections are not probed.
host=$1 port=$2 db=$3 user=$4 PGPASSWORD=$5 root=$6
export PGPASSWORD
base="host=$host port=$port dbname=$db user=$user connect_timeout=10"
step() { echo "STEP $1"; sleep 0.5; }
result() {
    name=$1; shift
    if output=$("$@" 2>&1); then
        echo "RESULT $name ok $(echo "$output" | tr '\n' ' ' | cut -c1-300)"
    else
        echo "RESULT $name error $(echo "$output" | tr '\n' ' ' | cut -c1-300)"
    fi
}
echo "VERSION $(psql --version)"
if psql "host=/nonexistent oauth_issuer=https://issuer.invalid oauth_client_id=probe" -c '' 2>&1 \
        | grep -q 'invalid connection option'; then
    echo "OAUTH not offered"
else
    echo "OAUTH offered (oauth_issuer, oauth_client_id)"
fi
step require
result require psql -X -A -t "$base sslmode=require" -c 'SELECT 1'
step verify-full-untrusted
result verify-full-untrusted psql -X -A -t "$base sslmode=verify-full sslrootcert=system" -c 'SELECT 1'
step verify-full
result verify-full psql -X -A -t "$base sslmode=verify-full sslrootcert=$root" -c 'SELECT 1'
step direct-tls
result direct-tls psql -X -A -t "$base sslmode=verify-full sslrootcert=$root sslnegotiation=direct" -c 'SELECT 1'
step channel-binding-require
result channel-binding-require psql -X -A -t "$base sslmode=require channel_binding=require" -c 'SELECT 1'
step channel-binding-disable
result channel-binding-disable psql -X -A -t "$base sslmode=require channel_binding=disable" -c 'SELECT 1'
session="$base sslmode=require channel_binding=disable"
step simple
result simple psql -X -A -t "$session" -c 'DROP TABLE IF EXISTS probe_psql; CREATE TABLE probe_psql (id int, v text)'
step extended
result extended sh -c "printf '%s\\n' 'INSERT INTO probe_psql VALUES (\$1, \$2) \\bind 1 a \\g' | psql -X -A -t '$session'"
step batch
result batch sh -c "printf '%s\n' '\\startpipeline' \"INSERT INTO probe_psql VALUES (\\\$1, 'b') \\\\bind 1 \\\\sendpipeline\" \"INSERT INTO probe_psql VALUES (\\\$1, 'b') \\\\bind 2 \\\\sendpipeline\" '\\endpipeline' | psql -X -A -t '$session'"
step copy
result copy sh -c "printf '1\tc\n2\tc\n' | psql -X -A -t '$session' -c 'COPY probe_psql (id, v) FROM STDIN'"
step cancel
result cancel sh -c "psql -X -A -t '$session' -c 'SELECT pg_sleep(5)' & pid=\$!; sleep 1; kill -INT \$pid; wait \$pid"
echo DONE
