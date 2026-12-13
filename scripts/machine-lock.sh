#!/usr/bin/env bash
# Runs a command under the machine's lock for heavy jobs, which every project on this machine shares, so that a
# benchmark never runs while a build or another benchmark loads the machine.
#
#   scripts/machine-lock.sh benchmark -- <command...>   waits until nothing else holds the lock, then holds it alone
#   scripts/machine-lock.sh build -- <command...>       runs beside other builds, but never beside a benchmark
#   scripts/machine-lock.sh status                      shows who holds the lock and who waits
#
# The lock is ~/.cache/machine-heavy-jobs.lock (MACHINE_LOCK overrides it). A waiting benchmark leaves the marker
# <lock>.benchmark-waiting, and a build does not start while it is there, so builds cannot keep a benchmark waiting.
# The kernel releases the lock when its process ends, also after a crash, so no stale lock remains.
set -euo pipefail

lock="${MACHINE_LOCK:-$HOME/.cache/machine-heavy-jobs.lock}"
waiting="$lock.benchmark-waiting"
holders="$lock.holders"
mkdir -p "$(dirname "$lock")"
touch "$lock" "$holders"

usage() {
    sed -n '2,11p' "$0" | sed 's/^# \{0,1\}//' >&2
    exit 2
}

status() {
    echo "lock: $lock"
    if [[ -e "$waiting" ]]; then
        echo "benchmark waiting: $(cat "$waiting")"
    fi
    local alive=0
    while IFS='|' read -r pid kind dir since command; do
        if [[ -n "$pid" ]] && kill -0 "$pid" 2>/dev/null; then
            echo "held ($kind) by pid $pid since $since in $dir: $command"
            alive=1
        fi
    done < "$holders"
    [[ $alive == 1 ]] || echo "free"
}

[[ $# -ge 1 ]] || usage
kind="$1"
shift
case "$kind" in
status) status; exit 0 ;;
benchmark | build) ;;
*) usage ;;
esac
[[ "${1:-}" == "--" ]] && shift
[[ $# -ge 1 ]] || usage

exec 9<"$lock"
started=$SECONDS
note() { echo "machine-lock: $(date +%H:%M:%S) $*" >&2; }

if [[ "$kind" == benchmark ]]; then
    until flock -x -n 9; do
        echo "pid $$ in $PWD since $(date +%H:%M:%S)" > "$waiting"
        note "benchmark waits $((SECONDS - started)) s for: $(status | grep '^held' | head -3 | tr '\n' ';')"
        sleep 10
    done
    rm -f "$waiting"
else
    while [[ -e "$waiting" ]] || ! flock -s -n 9; do
        if [[ -e "$waiting" ]] && ! kill -0 "$(awk '{print $2}' "$waiting")" 2>/dev/null; then
            rm -f "$waiting"
            continue
        fi
        note "build waits $((SECONDS - started)) s for a benchmark"
        sleep 10
    done
fi

echo "$$|$kind|$PWD|$(date +%H:%M:%S)|$*" >> "$holders"
note "$kind holds the lock after $((SECONDS - started)) s"
set +e
# The command runs without the lock's descriptor: a process it leaves running, such as a VM, must not keep holding the
# lock after the command ended. This script holds the lock until the command returns.
"$@" 9<&-
code=$?
set -e
grep -v "^$$|" "$holders" > "$holders.tmp" || true
mv "$holders.tmp" "$holders"
exit $code
