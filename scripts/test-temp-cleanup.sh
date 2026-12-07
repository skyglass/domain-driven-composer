#!/usr/bin/env bash
# Deletes the temporary files that Slow tests and benchmarks leave behind, after every such run:
#
#   scripts/test-temp-cleanup.sh            # report and delete them
#   scripts/test-temp-cleanup.sh --dry-run  # only report them
#
# A test that is stopped or crashes leaves its JUnit @TempDir behind, and a benchmark gateway writes about a gigabyte of
# journal per pair of comparison rounds. In /tmp, which is a tmpfs on Fedora, they take memory: 11 GB of leftovers once
# made the kernel kill the Docker daemon. The script refuses to run while a Maven test run is active, because the
# files may still be in use. Benchmark results are never deleted: they belong in doc/experiments, which it never
# touches, and a temporary directory holding measurement files (*.csv, *.json, *.md) is kept and reported. See the
# manage-test-docker skill.
set -euo pipefail

PROJECT_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
readonly PROJECT_ROOT
readonly TEMP="${TMPDIR:-/tmp}"

dry_run=false
for arg in "$@"; do
    case "$arg" in
        --dry-run) dry_run=true ;;
        *) echo "Unknown argument: $arg" >&2; exit 2 ;;
    esac
done

# Only Java processes count: a shell whose command line merely names these classes is no test run.
if pgrep -u "$(id -u)" -f '^[^ ]*java .*(surefirebooter|failsafe|GatewayBenchmarkApplication)' > /dev/null; then
    echo "A Maven test run or a benchmark gateway is still running; run this after it ends." >&2
    exit 1
fi

# Only what tests and benchmarks of this project create, and only the current user's.
leftovers() {
    find "$TEMP" -maxdepth 1 -user "$(id -u)" \( -name 'junit-*' -o -name 'benchmark-server-*.log' \
        -o -name 'gateway-benchmark-proxies*' \) -print 2> /dev/null
    find "$PROJECT_ROOT" -path '*/target/benchmark-journals' -prune -type d -print 2> /dev/null
}

mapfile -t candidates < <(leftovers | sort --unique)

# Benchmark results are evidence and are never deleted: they belong in doc/experiments (committed), which no pattern
# above matches, and a path there is refused anyway. A temporary directory that holds measurement files is kept and
# reported, because a run may have written its results there (-Dbenchmark.output), so a person decides.
paths=()
for path in "${candidates[@]}"; do
    if [[ "$(realpath -m "$path")" == "$PROJECT_ROOT/doc"* ]]; then
        echo "  kept, inside doc/: $path"
    elif [[ -d "$path" && "$path" != */target/benchmark-journals ]] \
        && find "$path" -type f \( -name '*.csv' -o -name '*.json' -o -name '*.md' \) -print -quit | grep -q .; then
        echo "  kept, holds measurement files (*.csv, *.json, *.md); move them to doc/experiments or delete by hand: $path"
    else
        paths+=("$path")
    fi
done
if ((${#paths[@]} == 0)); then
    echo "Temporary test files: none"
else
    echo "Temporary test files: ${#paths[@]}, $(du -csh "${paths[@]}" 2> /dev/null | tail -1 | cut -f1)"
    # The large ones by name; JUnit leaves many empty directories, which only count.
    du -s --block-size=1M "${paths[@]}" 2> /dev/null | sort -rn | awk '$1 >= 1 { printf "  %6d MiB  %s\n", $1, $2 }'
    if [[ "$dry_run" == false ]]; then
        rm -rf -- "${paths[@]}"
        echo "Deleted."
    fi
fi
df -h "$TEMP" | tail -1
