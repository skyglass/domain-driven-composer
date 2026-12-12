#!/usr/bin/env bash
# shellcheck disable=SC2054 # -Dtest.excludeTags is one Maven property, whose value holds a comma
# shellcheck disable=SC2153 # SCOPE, UNIT_TESTS, IT_TESTS, JAVA_CHANGED, CHANGED_CLASSES, and CUCUMBER_FEATURES come from scripts/affected-tests.py
# The check of every change (ADR-34): what the Daily CI build runs, on this machine, against the shared database container. It stops at the
# first failure and lists the warnings of each step, which must be fixed, or explained in the pull request. Tests tagged Slow
# run only in the daily CI build, or here when the user asks for them.
#
# Usage: scripts/local-ci.sh [--affected] [--sonar] [--slow]
#   --affected  the scoped pre-merge check: only the tests of the bounded contexts the change touched, without Slow tests,
#               the architecture, layout, and catalog tests, and a smoke set; the coverage gate covers the changed classes;
#               documentation-only changes run the trace and the document checks. The Daily CI runs everything else,
#               Slow tests included (scripts/affected-tests.py selects the tests).
#   --sonar     also runs the local SonarQube analysis, required before a merge
#   --slow      also runs the integration tests tagged Slow, only when the user asks
# Logs:  a temporary directory, or LOCAL_CI_LOGS, which it prints, because `mvn clean` removes target/ while the steps run
# Needs: JDK 25 and 27 in ~/.m2/toolchains.xml, zizmor or uvx, gitleaks, .tools/grype/grype or grype, and Docker or podman
set -euo pipefail

# A suspended machine freezes the tests, and a fork that sleeps past its timeout is killed, so the run keeps the machine
# awake, closing the lid included, where systemd can inhibit it.
if [[ -z "${LOCAL_CI_AWAKE:-}" ]] && command -v systemd-inhibit > /dev/null \
    && systemd-inhibit --what=sleep:handle-lid-switch --who=local-ci --why=probe true 2> /dev/null; then
    export LOCAL_CI_AWAKE=1
    exec systemd-inhibit --what=sleep:handle-lid-switch --who=local-ci --why="scripts/local-ci.sh is running" "$0" "$@"
fi

# Internal runs send no telemetry (constr~no-internal-telemetry~1).
export TESTCONTAINERS_CHECKS_DISABLE=true

PROJECT_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
readonly PROJECT_ROOT
readonly LOGS="${LOCAL_CI_LOGS:-$(mktemp -d "${TMPDIR:-/tmp}/local-ci.XXXXXX")}"
readonly WARNINGS='\[WARNING\]|WARNING:|warning:|SLF4J\(W\)'
# Expected warnings, each confirmed by the maintainer: Cucumber says so whenever the scoped check selects features.
readonly EXPECTED_WARNINGS='Discovering tests using the cucumber\.features property\. Other discovery selectors are ignored!'
readonly MAVEN=(./mvnw --batch-mode --no-transfer-progress -Dorg.slf4j.simpleLogger.showDateTime=true
    -Dorg.slf4j.simpleLogger.dateTimeFormat=HH:mm:ss)

run_sonar=false
affected=false
slow_tests=()
for option in "$@"; do
    case "$option" in
        --affected) affected=true ;;
        --sonar) run_sonar=true ;;
        --slow) slow_tests=(-Dtest.excludeTags=pending,Benchmark) ;;
        *) echo "Usage: $0 [--affected] [--sonar] [--slow]" >&2; exit 2 ;;
    esac
done

run_step() {
    local name="$1"; shift
    local start=$SECONDS log="$LOGS/$name.log" count
    if "$@" > "$log" 2>&1; then
        count="$(grep -E "$WARNINGS" "$log" | grep -cvE "$EXPECTED_WARNINGS" || true)"
        echo "ok    $name ($((SECONDS - start)) s, $count warning line(s))"
        # `head` deliberately closes the pipe after the first 20 lines; do not
        # let that expected SIGPIPE turn an otherwise successful check into a
        # false CI failure under `pipefail`.
        [[ "$count" == 0 ]] || { grep -E "$WARNINGS" "$log" | grep -vE "$EXPECTED_WARNINGS" | sort -u | cut -c1-200 | head -20 || true; }
    else
        echo "FAILED $name ($((SECONDS - start)) s), log: $log"
        tail -40 "$log"
        exit 1
    fi
}

# The measures of ADR-54 next to the coverage: the modularity report of ModularityMetricsTest, which every build runs,
# and the maintainability measures of the local SonarQube, when it ran.
show_quality_report() {
    local report=ddc-gateway/target/modularity-report.txt
    [[ -f "$report" ]] && cat "$report"
    [[ -f "$LOGS/sonar.log" ]] && grep -A6 "== Maintainability" "$LOGS/sonar.log" || true
}

lint_workflows() {
    if command -v zizmor > /dev/null; then
        zizmor --offline --config .github/zizmor.yml .github/workflows
    else
        uvx zizmor --offline --config .github/zizmor.yml .github/workflows
    fi
}

# Secrets in the branch's own commits (constr~no-secrets-in-the-repository~1); the pre-commit hook checks staged changes.
scan_secrets() {
    git fetch --quiet origin main
    gitleaks git --no-banner --redact --log-opts="origin/main..HEAD" .
}

build_on_jdk_27() {
    # This is a source- and test-compatibility check, not a coverage run. The
    # JDK 25 test JVM and JDK 27 classes otherwise make JaCoCo report stale
    # execution data as warnings.
    "${MAVEN[@]}" clean verify --projects '!:ddc-root' -DtrimStackTrace=false -Djava.version=27 \
        -Djacoco.skip=true -DskipITs
}

verify_project() {
    # shellcheck disable=SC1091
    source scripts/testcontainers-env.sh
    "${MAVEN[@]}" clean verify -DtrimStackTrace=false \
        "${slow_tests[@]}"
}

# The scoped check (--affected): the selected tests only, without Slow ones, which the Daily CI runs .
build_on_jdk_27_compile_only() {
    "${MAVEN[@]}" clean test-compile --projects '!:ddc-root' -Djava.version=27 -Djacoco.skip=true
}

verify_affected() {
    # shellcheck disable=SC1091
    source scripts/testcontainers-env.sh
    local integration=(-DskipITs)
    if [[ "$IT_TESTS" == "ALL" ]]; then
        integration=()  # every integration test: each failsafe execution keeps its own includes
    elif [[ -n "$IT_TESTS" ]]; then
        # -Dit.test overrides the includes and excludes of every failsafe execution, so it never names the Cucumber
        # suites, which run only in run-cucumber-suites (their own property); elsewhere they would find no scenario.
        local cucumber=NONE others=() pattern features=()
        IFS=, read -ra patterns <<< "$IT_TESTS"
        for pattern in "${patterns[@]}"; do
            if [[ "$pattern" == *CucumberIT ]]; then cucumber='**/*CucumberIT.java'; else others+=("$pattern"); fi
        done
        if [[ "$cucumber" != NONE && -n "${CUCUMBER_FEATURES:-}" ]]; then
            # Only the features of the changed glue, through the gateway's use-case suite (paths from its module).
            cucumber='**/GatewayCucumberIT.java'
            # Its own property: -Dcucumber.features would also replace the unit tests' DomainClassCucumberTest selection.
            features=(-Dcucumber.it.features="../${CUCUMBER_FEATURES//,/,../}")
        fi
        [[ ${#others[@]} -eq 0 ]] && others=(NoOtherIntegrationTestIT)
        integration=(-Dit.test="$(IFS=,; echo "${others[*]}"),!**/*CucumberIT*" -Dcucumber.it.test="$cucumber"
            "${features[@]}" -Dfailsafe.failIfNoSpecifiedTests=false)
    fi
    "${MAVEN[@]}" clean verify -DtrimStackTrace=false \
        -Dtest.excludeTags=pending,Slow,Benchmark -Dtest="$UNIT_TESTS" -Dsurefire.failIfNoSpecifiedTests=false \
        "${integration[@]}"
}

check_documents() {
    "${MAVEN[@]}" -q verify -DskipUnitTests=true -DskipITs
    "${MAVEN[@]}" -q test --projects ddc-gateway --also-make -Djacoco.skip=true -Dtest="$UNIT_TESTS" \
        -Dsurefire.failIfNoSpecifiedTests=false
}


scan_dependencies() {
    local grype=.tools/grype/grype
    [[ -x "$grype" ]] || grype=grype
    "$grype" dir:ddc-gateway/target --config .grype.yaml --fail-on high -q -o table
    echo "Review what is ignored (.grype.yaml):"
    "$grype" dir:ddc-gateway/target --config .grype.yaml --show-suppressed -q -o table
}

sonar_analysis() {
    # shellcheck disable=SC1091
    source scripts/testcontainers-env.sh
    scripts/sonar-local.sh --skip-build
}

cd "$PROJECT_ROOT"
echo "Logs: $LOGS"
# When the host runs out of memory, its OOM killer stops the largest process, which may be the test database. The
# build and the JVMs it starts offer themselves first instead; raising the score needs no root.
echo 500 > /proc/self/oom_score_adj 2>/dev/null || true
available_kib=$(awk '/^MemAvailable:/ {print $2}' /proc/meminfo 2>/dev/null || echo 0)
if [[ "${available_kib:-0}" -gt 0 && "$available_kib" -lt 6291456 ]]; then
    echo "WARNING: only $((available_kib / 1048576)) GiB of memory are available; the integration tests need about 6 GiB." \
        "Stop other builds, SonarQube, or virtual machines first."
fi
if [[ ${#slow_tests[@]} -gt 0 ]]; then
    # Slow tests leave temporary files behind when they fail or are stopped; delete them also after a failed step.
    trap 'scripts/test-temp-cleanup.sh || true' EXIT
fi
run_step project-files python3 -I scripts/project-files.py check
run_step lint-workflows lint_workflows
run_step scan-secrets scan_secrets
if [[ "$affected" == true ]]; then
    git fetch --quiet origin main
    eval "$(python3 -I scripts/affected-tests.py origin/main)"
    echo "Scope: $SCOPE; unit tests: $UNIT_TESTS; integration tests: ${IT_TESTS:-none}"
    if [[ "$SCOPE" == docs ]]; then
        run_step documents check_documents
        echo "Local CI (documentation scope) passed."
        exit 0
    fi
    [[ "$JAVA_CHANGED" == true ]] && run_step build-on-jdk-27 build_on_jdk_27_compile_only
    run_step verify verify_affected
    if [[ -n "$CHANGED_CLASSES" ]]; then
        COVERAGE_CLASSES="$CHANGED_CLASSES" run_step coverage scripts/check-coverage.sh unit
    else
        echo "skip  coverage (no production class changed)"
    fi
    run_step scan-dependencies scan_dependencies
    if [[ "$run_sonar" == true && -n "$CHANGED_CLASSES" ]]; then
        COVERAGE_CLASSES="$CHANGED_CLASSES" run_step sonar sonar_analysis
    elif [[ "$run_sonar" == true ]]; then
        COVERAGE_GATE=skip run_step sonar sonar_analysis
    fi
    show_quality_report
    echo "Local CI (affected scope) passed; the Daily CI runs the rest."
    exit 0
fi
run_step build-on-jdk-27 build_on_jdk_27
run_step verify verify_project
run_step coverage scripts/check-coverage.sh all
run_step scan-dependencies scan_dependencies
if [[ "$run_sonar" == true ]]; then
    run_step sonar sonar_analysis
fi
show_quality_report
echo "Local CI passed. Clean up afterwards with the manage-test-docker skill."
