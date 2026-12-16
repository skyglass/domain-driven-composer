#!/bin/sh
# StatementRoundTripIT with psql (libpq): the corpus line by line, then the driver features.
host=$1 port=$2 db=$3 user=$4 PGPASSWORD=$5 root=$6 corpus=$7
export PGPASSWORD
conninfo="host=$host port=$port dbname=$db user=$user sslmode=verify-full sslrootcert=$root connect_timeout=10"
number=0
while IFS= read -r sql; do
    number=$((number + 1))
    [ -z "$sql" ] && continue
    echo "LINE $number $(psql -X -A -t -v VERBOSITY=terse "$conninfo" -c "$sql" 2>&1 | tr '\n' ' ')"
done < "$corpus"
# The corpus runs with psql's default channel binding, the features with channel binding required (ADR-161).
conninfo="$conninfo channel_binding=require"
feature() {
    name=$1; shift
    if output=$("$@" 2>&1); then
        echo "FEATURE $name ok $(echo "$output" | tr '\n' ' ')"
    else
        echo "FEATURE $name error $(echo "$output" | tr '\n' ' ')"
    fi
}
psql -X -q "$conninfo" -c 'DROP TABLE IF EXISTS round_trip_psql; CREATE TABLE round_trip_psql (id int, v text)'
feature prepared sh -c "printf '%s\\n' 'INSERT INTO round_trip_psql VALUES (\$1, \$2) \\bind 1 a \\g' | psql -X -A -t '$conninfo'"
feature pipeline sh -c "printf '%s\n' '\\startpipeline' \"INSERT INTO round_trip_psql VALUES (\\\$1, 'b') \\\\bind 1 \\\\sendpipeline\" \"INSERT INTO round_trip_psql VALUES (\\\$1, 'b') \\\\bind 2 \\\\sendpipeline\" '\\endpipeline' | psql -X -A -t '$conninfo'"
feature copy sh -c "printf '1\tc\n2\tc\n' | psql -X -A -t '$conninfo' -c 'COPY round_trip_psql (id, v) FROM STDIN'"
feature gateway-schema sh -c "psql -X -A -t -v ON_ERROR_STOP=1 '$conninfo' -c 'SHOW GATEWAY SCHEMAS' && psql -X -A -t \
    -v VERBOSITY=terse '$conninfo' -c 'CREATE GATEWAY SCHEMA rt_psql' 2>&1 | grep 'E-SGC-118'"
output=$(sh -c "psql -X -A -t '$conninfo' -c 'SELECT pg_sleep(5)' & pid=\$!; sleep 1; kill -INT \$pid; wait \$pid" 2>&1)
if echo "$output" | grep -q 'canceling statement'; then
    echo "FEATURE cancel ok cancelled"
else
    echo "FEATURE cancel error $output"
fi
psql -X -q "$conninfo" -c 'DROP TABLE round_trip_psql'
echo DONE
