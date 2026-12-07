#!/usr/bin/env bash
# Pre-commit trace synchronization: arc42/C4 views, process diagrams, use cases, scenarios, their document evidence,
# and one OFT graph (ADR-36, ADR-37).
set -euo pipefail
readonly T=ddc-gateway/src/test/java/io/github/skyglass/ddc/gateway
readonly WATCHED_PATHS=(
    doc/design doc/system_requirements.md doc/end_to_end_testing_scenarios.md doc/backlog doc/changesets
    "$T/architecture" "$T/bdd" "$T/e2e" "$T/ModularityTest.java" ddc-gateway/src/main/java
)
if ! git diff --cached --name-only --diff-filter=ACMR -- "${WATCHED_PATHS[@]}" | grep -q .; then
    exit 0
fi
if ! git diff --quiet -- "${WATCHED_PATHS[@]}"; then
    echo "Architecture/document/OFT changes must be fully staged before commit." >&2
    echo "Stage the synchronized documentation and test changes, then commit again." >&2
    exit 1
fi
./mvnw --batch-mode --no-transfer-progress -pl ddc-gateway -am test \
    -Dtest='io.github.skyglass.ddc.gateway.architecture.**,ModularityTest,*LayoutTest,DomainClassCucumberTest' \
    -Dsurefire.failIfNoSpecifiedTests=false
# The root aggregator traces doc/ and every module as one graph; per-module traces would be incomplete.
exec ./mvnw --batch-mode --no-transfer-progress -pl :ddc-root -DskipTests \
    org.itsallcode:openfasttrace-maven-plugin:3.1.0:trace
