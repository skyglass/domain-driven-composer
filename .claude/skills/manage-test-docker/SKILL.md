---
name: manage-test-docker
description: Keep the Docker environment of integration tests fast and small - reuse the one shared PostgreSQL container and its network between runs and test JVMs, avoid unnecessary restarts, remove stopped test containers afterwards, and delete the temporary files of every Slow test run and every benchmark run. Use after running integration tests, Slow tests, benchmarks, or the local CI pipeline, when the shared database container fails to start or is duplicated, when the disk fills up, and when the host runs out of memory.
---

# Reuse the test environment, and clean up what cannot be reused

Starting a database container and pulling its image costs time, so keep what can be reused and remove only what
cannot. A full disk makes a database fail with a misleading error.

## One shared database container per build (ADR-35)

`SharedTestDatabase` (module `sgc-test-support`) starts or reuses **one** PostgreSQL container for every test JVM of a
build (`withReuse(true)`, `TESTCONTAINERS_REUSE_ENABLE=true` from `scripts/testcontainers-env.sh`). It locks
`shared-test-database.lock` in the temporary folder while it starts the container, so two JVMs never create two.
Three rules keep it single and safe; `SharedTestDatabaseTest` proves each:

1. **Start or reuse the container before any `Testcontainers.exposeHostPorts`.** Port forwarding changes the reuse
   hash, and a container started afterwards gets a different hash: a second container.
2. **A JVM that created the container fresh counts the once-per-build purge as done.** Otherwise a second JVM, seeing
   a reused container, purges the database while the first one's tests run. The purge marker lives in the database
   (a row of the build ID), never only in a JVM.
3. **Creating the shared Docker network `sgc_test_network` tolerates a `409 Conflict`** from a JVM that created it at
   the same moment: look the network up by name and use it.

`scripts/docker-test-cleanup.sh` removes a running duplicate with the same reuse hash (never during a test run).

**No routine restarts:** keep Docker and the shared container running between checks; restart Docker only after a
Testcontainers port failure (connection refused, a TLS handshake error) or when the user asks.

## No telemetry

Internal runs send no telemetry (`constr~no-internal-telemetry~1`, ADR-49): `scripts/testcontainers-env.sh` sets
`TESTCONTAINERS_CHECKS_DISABLE=true` and nothing in the build, the tests, or the containers reports usage anywhere.

## After integration tests or the local CI pipeline

Run this at the end, also after a failed run:

```shell
source scripts/testcontainers-env.sh
scripts/docker-test-cleanup.sh            # --dry-run to look first
```

It removes stopped test containers and dangling images, and reports disk use.

## After every Slow test run and every benchmark run: delete their temporary files

```shell
scripts/test-temp-cleanup.sh --dry-run   # what is left, and how large
scripts/test-temp-cleanup.sh             # delete it
```

It deletes only what tests and benchmarks of this project create (JUnit `@TempDir` directories `junit-*`, benchmark
logs), refuses while a Maven test run is still running, and never touches `doc/`. Benchmark results are evidence and go
to `doc/experiments/`. `/tmp` is a `tmpfs` on Fedora, so leftovers there take memory: when Docker suddenly fails, check
`docker info` and `journalctl -k | grep -i oom` first.

## What stays, and why

| Resource | Keep it? | Why |
|---|---|---|
| Docker network `sgc_test_network` | **Yes, always** | Every test container joins it, and the reused database stays on it (`TestNetwork`) |
| The running shared PostgreSQL container | **Yes, between runs** | `SharedTestDatabase` reuses it, so the next run starts at once |
| Images of the supported versions (PostgreSQL, Keycloak) | **Yes** | Pulling them again costs time |
| SonarQube container and its data volume | **Yes** | `scripts/sonar-local.sh --stop` stops it when the memory is needed |
| Stopped test containers | **No** | Testcontainers reuses only a running one |
| Temporary files of Slow tests and benchmarks | **No** | Never reused (`scripts/test-temp-cleanup.sh`) |
| Dangling images, images of unsupported versions | **No** | Remove with `docker image rm` once no test needs them |

Never run `docker system prune --all` or remove the running shared container as routine cleanup.

## Isolation on a shared database

A test must work on a reused database that another test JVM uses at the same time (ADR-35): every database, schema,
role, and stream it creates has a name only it uses (a random suffix or its class's prefix), it removes only what it
created, and it never touches the gateway's configuration schema (Spring contexts get `ConfigurationDatabase.SCHEMA`).
A test that starts a container of its own is tagged `Slow` and with its environment (`Keycloak`, `SecondDatabase`),
so it runs in that group (`IntegrationTestIsolationArchitectureTest`). `-Dintegration-test.fork-count=1` runs the
integration tests one after another for debugging.

## When the database container does not start

1. **Docker unreachable:** `docker info`. Start only the Docker daemon this project uses; never other VMs or services.
2. **Disk full:** `df -h` and `docker system df`; run the cleanup.
3. **Two shared containers:** stop the test run, then `scripts/docker-test-cleanup.sh`; find the cause among the three
   rules above before rerunning.
4. **Reused container broken:** look at `docker logs --tail 50 <name>`, then remove that one container and let the
   next run create a new one.

## Agents

* **Agents only with permission (maintainer, 2026-12-13):** never start a subagent or parallel agents on your own; ask the maintainer each time and start one only after an explicit yes. Do the work yourself otherwise.
