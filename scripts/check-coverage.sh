#!/usr/bin/env bash
# Reports unit test and integration test coverage separately, from the JaCoCo reports that
# `./mvnw verify` writes in ddc-coverage (every product module, without ddc-test-support).
# Coverage is computed like Sonar's: covered lines and branches over all lines and branches.
# Prints the coverage and every class below the minimum. Unit test coverage is a gate; integration
# test coverage is only reported, unless MIN_IT_COVERAGE is set (integration tests are chosen by
# risk, not to reach a number, see doc/developer_guide.md "Test coverage").
# Exit code 0 means enough coverage; 1 means too little coverage or a missing report.
#
# Usage: scripts/check-coverage.sh [unit|integration|all]   (default: all)
#   COVERAGE_CLASSES   optional comma-separated source paths; only these classes are gated (scripts/local-ci.sh --affected)
#   MIN_UNIT_COVERAGE  minimum unit test coverage in percent (default 90)
#   MIN_IT_COVERAGE    optional minimum integration test coverage in percent (default: none)
set -euo pipefail

readonly MIN_UNIT_COVERAGE="${MIN_UNIT_COVERAGE:-90}"
readonly MIN_IT_COVERAGE="${MIN_IT_COVERAGE:-0}"
readonly UNIT_REPORT="ddc-coverage/target/site/jacoco-unit-tests/jacoco.xml"
readonly IT_REPORT="ddc-coverage/target/site/jacoco-integration-tests/jacoco.xml"
PROJECT_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
readonly PROJECT_ROOT

check_report() {
    local label="$1" report="$PROJECT_ROOT/$2" minimum="$3"
    if [[ ! -s "$report" ]]; then
        echo "== $label coverage: no report $2 (did the tests run?) =="
        return 1
    fi
    python3 -I - "$report" "$label" "$minimum" <<'PYTHON'
import sys
import xml.etree.ElementTree as ET

report, label, minimum = sys.argv[1], sys.argv[2], float(sys.argv[3])

def coverage(element):
    counters = {c.get("type"): c for c in element.findall("counter")}
    covered = total = 0
    for kind in ("LINE", "BRANCH"):
        if kind in counters:
            covered += int(counters[kind].get("covered"))
            total += int(counters[kind].get("covered")) + int(counters[kind].get("missed"))
    return (100.0 * covered / total if total else 100.0), total - covered

root = ET.parse(report).getroot()
# With COVERAGE_CLASSES (comma-separated paths such as io/github/skyglass/ddc/gateway/eventstore/X.java), only those classes count:
# the scoped pre-merge check of scripts/local-ci.sh --affected gates the classes a change touched.
import os
# The Spring Boot start class runs only as a whole application; GatewayApplicationIT covers it (maintainer, 2026-12-07).
NOT_UNIT_TESTABLE = {"io/github/skyglass/ddc/gateway/GatewayApplication.java"} if label == "Unit test" else set()
# Code that ANTLR generates from the statement grammars (ADR-178, the gateway statements) is not ours to cover: its rules are tested through
# PostgresqlStatementAnalyzerTest and the scenarios, and Sonar excludes generated sources too (maintainer, 2026-12-10).
GENERATED_PACKAGES = {"io/github/skyglass/ddc/database/postgresql/grammar",
                      "io/github/skyglass/ddc/gateway/intake/internal/adapter/antlr/grammar"}
for package in list(root.iter("package")):
    if package.get("name") in GENERATED_PACKAGES:
        for counter in package.findall("counter"):
            package.remove(counter)
        for source in package.findall("sourcefile"):
            package.remove(source)
for counter in root.findall("counter"):
    root.remove(counter)
selected = [name for name in os.environ.get("COVERAGE_CLASSES", "").split(",") if name and name not in NOT_UNIT_TESTABLE]
if os.environ.get("COVERAGE_CLASSES") and not selected:
    print(f"== {label} coverage: no changed class to gate ==")
    sys.exit(0)
if selected:
    sources = [(package, source) for package in root.iter("package") for source in package.findall("sourcefile")
               if f"{package.get('name')}/{source.get('name')}" in selected]
    covered = total = 0
    for _, source in sources:
        for counter in source.findall("counter"):
            if counter.get("type") in ("LINE", "BRANCH"):
                covered += int(counter.get("covered"))
                total += int(counter.get("covered")) + int(counter.get("missed"))
    value = 100.0 * covered / total if total else 100.0
    print(f"== {label} coverage of the {len(sources)} changed class(es): {value:.1f}% (minimum {minimum:g}%) ==")
    for package, source in sources:
        part, missing = coverage(source)
        if minimum > 0 and part < minimum:
            print(f"{package.get('name')}/{source.get('name')}: {label.upper()} COVERAGE {part:.1f}% ({missing} uncovered)")
    sys.exit(0 if value >= minimum else 1)
covered = total = 0
for package in root.iter("package"):
    for source in package.findall("sourcefile"):
        if f"{package.get('name')}/{source.get('name')}" in NOT_UNIT_TESTABLE:
            continue
        for counter in source.findall("counter"):
            if counter.get("type") in ("LINE", "BRANCH"):
                covered += int(counter.get("covered"))
                total += int(counter.get("covered")) + int(counter.get("missed"))
overall, uncovered = (100.0 * covered / total if total else 100.0), total - covered
limit = f"minimum {minimum:g}%" if minimum > 0 else "reported only"
print(f"== {label} coverage: {overall:.1f}% ({limit}), {uncovered} uncovered line(s) and branch(es) ==")
for package in root.iter("package"):
    for source in package.findall("sourcefile"):
        if f"{package.get('name')}/{source.get('name')}" in NOT_UNIT_TESTABLE:
            continue
        value, missing = coverage(source)
        if minimum > 0 and value < minimum:
            print(f"{package.get('name')}/{source.get('name')}: {label.upper()} COVERAGE {value:.1f}% ({missing} uncovered)")
sys.exit(0 if overall >= minimum else 1)
PYTHON
}

status=0
case "${1:-all}" in
    unit) check_report "Unit test" "$UNIT_REPORT" "$MIN_UNIT_COVERAGE" || status=1 ;;
    integration) check_report "Integration test" "$IT_REPORT" "$MIN_IT_COVERAGE" || status=1 ;;
    all)
        check_report "Unit test" "$UNIT_REPORT" "$MIN_UNIT_COVERAGE" || status=1
        check_report "Integration test" "$IT_REPORT" "$MIN_IT_COVERAGE" || status=1
        ;;
    *) echo "Usage: $0 [unit|integration|all]" >&2; exit 2 ;;
esac
exit "$status"
