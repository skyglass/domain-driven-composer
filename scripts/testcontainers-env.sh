#!/usr/bin/env bash
# Source this before Maven runs that start Testcontainers: `source scripts/testcontainers-env.sh` (manage-test-docker).
# It reuses the one shared database container between runs and test JVMs (ADR-35), turns off Testcontainers' start-up
# checks, which report nothing anywhere (constr~no-internal-telemetry~1), and finds a working Docker API: the current
# DOCKER_HOST, the default Docker socket, or the user's podman socket.
export TESTCONTAINERS_REUSE_ENABLE=true
export TESTCONTAINERS_CHECKS_DISABLE=true
docker_api_works() { DOCKER_HOST="$1" docker version --format '{{.Server.Version}}' > /dev/null 2>&1; }
if [[ -n "${DOCKER_HOST:-}" ]] && docker_api_works "$DOCKER_HOST"; then
    :
elif [[ -S /var/run/docker.sock ]] && docker_api_works unix:///var/run/docker.sock; then
    export DOCKER_HOST=unix:///var/run/docker.sock
elif [[ -S "${XDG_RUNTIME_DIR:-/run/user/$(id -u)}/podman/podman.sock" ]]; then
    export DOCKER_HOST="unix://${XDG_RUNTIME_DIR:-/run/user/$(id -u)}/podman/podman.sock"
    # Podman runs rootless: Ryuk cannot reach the socket from inside a container.
    export TESTCONTAINERS_RYUK_DISABLED=true
else
    echo "No Docker API found: start Docker or 'systemctl --user start podman.socket'" >&2
fi
