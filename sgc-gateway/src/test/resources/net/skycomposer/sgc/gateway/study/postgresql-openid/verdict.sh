# The verdict of the psql device-flow case from psql's output (PostgresqlOpenidLoginProbeIT).
out=$1
user=$(sed -n 's/^user //p' "$out")
if [ -n "$user" ] && grep -q '^read ' "$out"; then
  if grep -q 'permission denied' "$out"; then echo "ok $user read denied"; else echo "ok $user read allowed"; fi
else
  echo "refused $(grep -m1 -E 'error|FATAL' "$out")"
fi
