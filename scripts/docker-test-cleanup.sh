#!/usr/bin/env bash
# Removes what integration tests leave behind in Docker and in temporary files (scripts/test-temp-cleanup.sh), and
# keeps what the next run can reuse:
#
#   source scripts/testcontainers-env.sh
#   scripts/docker-test-cleanup.sh            # remove stopped test containers and dangling images
#   scripts/docker-test-cleanup.sh --dry-run  # only show them
#
# The running shared database container is reused by the next run (SharedTestDatabase, TESTCONTAINERS_REUSE_ENABLE),
# and its image need not be pulled again, so neither is ever removed; only a running duplicate with the same reuse
# hash is, and never during a test run. See the manage-test-docker skill.
set -euo pipefail

dry_run=false
for arg in "$@"; do
    case "$arg" in
        --dry-run) dry_run=true ;;
        *) echo "Unknown argument: $arg" >&2; exit 2 ;;
    esac
done

# Stopped containers of Testcontainers runs and of the database image; a running container never matches.
stopped_containers() {
    {
        docker ps --all --quiet --filter status=exited --filter status=created --filter status=dead \
            --filter label=org.testcontainers=true
        docker ps --all --quiet --filter status=exited --filter status=created --filter status=dead \
            --filter ancestor=postgres
    } | sort --unique
}

# Running database containers that duplicate another with the same Testcontainers reuse hash: two test JVMs that started
# together each created one before SharedTestDatabase locked the start; all but the first listed are removed.
duplicate_database_containers() {
    docker ps --filter ancestor=postgres --format '{{.ID}} {{.Label "org.testcontainers.hash"}}' \
        | awk '$2 != "" { if (seen[$2]++) print $1 }'
}

test_run_active() {
    pgrep -f 'surefire|failsafe' > /dev/null
}

dangling_images() {
    docker images --quiet --filter dangling=true | sort --unique
}

mapfile -t duplicates < <(duplicate_database_containers)
if ((${#duplicates[@]} > 0)); then
    if test_run_active; then
        echo "Duplicate database containers: ${#duplicates[@]}; not removed while a test run is active"
    elif [[ "$dry_run" == true ]]; then
        echo "Duplicate database containers: ${#duplicates[@]}"
        docker ps --format '{{.ID}} {{.Names}} {{.Status}}' --filter ancestor=postgres
    else
        echo "Removing duplicate database containers: ${duplicates[*]}"
        docker rm --force --volumes "${duplicates[@]}" > /dev/null
    fi
fi

mapfile -t containers < <(stopped_containers)
mapfile -t images < <(dangling_images)

echo "Stopped test containers: ${#containers[@]}; dangling images: ${#images[@]}"
if [[ "$dry_run" == true ]]; then
    for container in "${containers[@]}"; do
        docker ps --all --size --format '{{.Names}} {{.Image}} {{.Status}} {{.Size}}' --filter "id=$container"
    done
else
    if ((${#containers[@]} > 0)); then
        docker rm --volumes "${containers[@]}" > /dev/null
    fi
    if ((${#images[@]} > 0)); then
        docker image rm "${images[@]}" > /dev/null
    fi
fi

docker system df

# Temporary files of Slow tests and benchmarks; it refuses, and says so, while a test run is active.
if [[ "$dry_run" == true ]]; then
    "$(dirname "${BASH_SOURCE[0]}")/test-temp-cleanup.sh" --dry-run || true
else
    "$(dirname "${BASH_SOURCE[0]}")/test-temp-cleanup.sh" || true
fi
