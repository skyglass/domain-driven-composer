#!/usr/bin/env bash
# Runs a SonarQube analysis against a local SonarQube Community container and
# prints every open issue and unreviewed security hotspot as file:line lines,
# and checks unit and integration test coverage separately with
# scripts/check-coverage.sh (unit tests at least 90%). Integration tests need Docker
# for the shared database: run `source scripts/testcontainers-env.sh` first.
# Exit code 0 means no findings and enough coverage; 1 means findings or too
# little coverage; 2 means a setup failure.
#
# Usage: scripts/sonar-local.sh [--skip-build] [--stop]
#   --skip-build  reuse target/ from a previous `./mvnw verify` (faster)
#   --stop        stop the local SonarQube container and exit
set -euo pipefail

readonly CONTAINER_NAME="sgc-sonarqube"
readonly VOLUME_NAME="sgc-sonarqube-data"
readonly IMAGE="docker.io/library/sonarqube:community"
readonly SONAR_PORT="${SONAR_PORT:-9001}"
readonly SONAR_URL="${SONAR_HOST_URL:-http://localhost:${SONAR_PORT}}"
readonly PROJECT_KEY="net.skycomposer.sgc:sql-gateway-composer"
readonly PROJECT_NAME="SQL Gateway Composer"
readonly SONAR_MAVEN_PLUGIN="org.sonarsource.scanner.maven:sonar-maven-plugin:5.8.0.7211:sonar"
# Closest local match to SonarCloud's default "Sonar way" Java profile; the
# server default "Sonar way core" misses common rules such as S106 and S1068.
readonly JAVA_QUALITY_PROFILE="Sonar way comprehensive"
readonly STATE_DIR="${XDG_CONFIG_HOME:-$HOME/.config}/sql-gateway-composer/sonar"
# Separate JaCoCo reports over all modules (sgc-coverage/pom.xml), checked by scripts/check-coverage.sh.
# sonar.coverage.exclusions below repeats their exclusion of the test infrastructure.
readonly UNIT_REPORT="sgc-coverage/target/site/jacoco-unit-tests/jacoco.xml"
readonly IT_REPORT="sgc-coverage/target/site/jacoco-integration-tests/jacoco.xml"
# Rule exceptions agreed with the maintainer: the naming fixtures break the naming rules on purpose; a module or
# context package that holds only its package-info.java is accepted until its first class arrives (2026-12-07);
# GatewayApplication, the three-line Spring Boot start, is covered by GatewayApplicationIT, not by unit tests.
# The JDBC driver implements java.sql, which decides its time types, its deprecated methods, and the identical bodies
# of the methods it answers alike (2026-12-11).
PROJECT_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
readonly PROJECT_ROOT

skip_build=false
for arg in "$@"; do
    case "$arg" in
        --skip-build) skip_build=true ;;
        --stop) stop_requested=true ;;
        *) echo "Unknown argument: $arg" >&2; exit 2 ;;
    esac
done

container_runtime() {
    if [[ -n "${CONTAINER_RUNTIME:-}" ]]; then
        echo "$CONTAINER_RUNTIME"
    elif command -v podman > /dev/null; then
        echo podman
    elif command -v docker > /dev/null; then
        echo docker
    else
        echo "Neither podman nor docker is installed" >&2
        exit 2
    fi
}

RUNTIME="$(container_runtime)"
readonly RUNTIME

if [[ "${stop_requested:-false}" == true ]]; then
    "$RUNTIME" stop "$CONTAINER_NAME"
    exit 0
fi

ensure_container_running() {
    if ! "$RUNTIME" container exists "$CONTAINER_NAME" 2> /dev/null \
        && ! "$RUNTIME" container inspect "$CONTAINER_NAME" > /dev/null 2>&1; then
        echo "Creating SonarQube container $CONTAINER_NAME ($IMAGE)..."
        "$RUNTIME" run -d --name "$CONTAINER_NAME" -p "127.0.0.1:${SONAR_PORT}:9000" \
            -v "$VOLUME_NAME:/opt/sonarqube/data" "$IMAGE" > /dev/null
    elif [[ "$("$RUNTIME" container inspect -f '{{.State.Running}}' "$CONTAINER_NAME")" != true ]]; then
        echo "Starting SonarQube container $CONTAINER_NAME..."
        "$RUNTIME" start "$CONTAINER_NAME" > /dev/null
    fi
}

# A container can run while its port no longer answers, as when the container runtime lost its port forwarding: after a
# minute without any answer (a starting SonarQube answers STARTING), the container is restarted once.
wait_until_up() {
    local status="" silent=0 restarted=false
    for _ in $(seq 1 120); do
        status="$(curl -fsS "$SONAR_URL/api/system/status" 2> /dev/null | jq -r .status || true)"
        [[ "$status" == UP ]] && return 0
        if [[ -z "$status" ]]; then
            silent=$((silent + 1))
        else
            silent=0
        fi
        if [[ "$silent" -ge 20 && "$restarted" == false ]]; then
            echo "SonarQube's container runs, but $SONAR_URL does not answer; restarting the container..."
            "$RUNTIME" restart "$CONTAINER_NAME" > /dev/null 2>&1 || "$RUNTIME" start "$CONTAINER_NAME" > /dev/null
            restarted=true
            silent=0
        fi
        sleep 3
    done
    echo "SonarQube at $SONAR_URL did not become UP (last status: ${status:-unreachable})" >&2
    exit 2
}

# Calls the SonarQube API as <user>[:password]: curl reads the credentials, and any further config lines, from standard
# input (--config -), so no secret is an argument that other processes could read (AGENTS.md, no secrets on a command line).
#   sonar_api <user:password> [<config line>...] -- <curl argument>...
sonar_api() {
    local credentials="$1" lines=()
    shift
    while [[ $# -gt 0 && "$1" != "--" ]]; do
        lines+=("$1")
        shift
    done
    shift
    { printf 'user = "%s"\n' "$credentials"; [[ ${#lines[@]} -eq 0 ]] || printf '%s\n' "${lines[@]}"; } \
        | curl -fsS --config - "$@"
}

# Prints a valid analysis token, creating admin credentials and a token on first use.
# Credentials stay outside the repository in $STATE_DIR.
analysis_token() {
    mkdir -p "$STATE_DIR"
    chmod 700 "$STATE_DIR"
    local token_file="$STATE_DIR/token" password_file="$STATE_DIR/admin-password"
    if [[ -s "$token_file" ]] \
        && sonar_api "$(cat "$token_file"):" -- "$SONAR_URL/api/authentication/validate" | jq -e .valid > /dev/null; then
        cat "$token_file"
        return
    fi
    local password
    if [[ -s "$password_file" ]]; then
        password="$(cat "$password_file")"
    else
        # Fresh container: replace the default admin/admin password with a random one.
        password="$(head -c 24 /dev/urandom | base64 | tr -dc 'A-Za-z0-9')Aa1!"
        # SonarQube's documented default login of a fresh container, replaced at once by the random password.
        sonar_api "admin:admin" "data-urlencode = \"password=$password\"" -- -X POST \
            "$SONAR_URL/api/users/change_password" --data-urlencode login=admin \
            --data-urlencode previousPassword=admin > /dev/null
        (umask 077 && printf '%s' "$password" > "$password_file")
    fi
    local token_name
    token_name="local-analysis-$(date +%s)"
    sonar_api "admin:$password" -- -X POST "$SONAR_URL/api/user_tokens/generate" \
        --data-urlencode "name=$token_name" | jq -r .token > "$token_file"
    chmod 600 "$token_file"
    cat "$token_file"
}

# Creates the project on first use and pins its Java quality profile.
ensure_project() {
    local token="$1"
    if [[ "$(sonar_api "$token:" -- -G "$SONAR_URL/api/projects/search" \
        --data-urlencode "projects=$PROJECT_KEY" | jq '.components | length')" -eq 0 ]]; then
        sonar_api "$token:" -- -X POST "$SONAR_URL/api/projects/create" \
            --data-urlencode "project=$PROJECT_KEY" --data-urlencode "name=$PROJECT_NAME" > /dev/null
    fi
    sonar_api "$token:" -- -X POST "$SONAR_URL/api/qualityprofiles/add_project" \
        --data-urlencode language=java --data-urlencode "qualityProfile=$JAVA_QUALITY_PROFILE" \
        --data-urlencode "project=$PROJECT_KEY" > /dev/null
}

run_analysis() {
    local token="$1"
    # clean: JaCoCo appends to existing .exec files, which would mix old runs into the coverage.
    local -a goals=(clean verify)
    [[ "$skip_build" == true ]] && goals=()
    # Sonar is configured only here, never in pom.xml or CI. Run from the
    # parent so that every module of the reactor is analyzed as one project.
    # Ignored findings: S4032 on the package-info.java of the Spring Modulith
    # modules (they declare the modules), and S2187 ("add some tests") on the
    # Cucumber glue classes *AcceptanceTest (ADR-8): Cucumber runs their steps
    # through GatewayCucumberIT, and UseCaseAcceptanceTestArchitectureTest
    # plus requirement tracing catch a missing or untested one. S2077 on
    # PostgresqlLogApplier: its SQL is built only from checked identifiers and
    # runs the buffered statement unchanged (thrt~the-appliers-sql-is-injected~1).
    (cd "$PROJECT_ROOT" && SONAR_TOKEN="$token" ./mvnw --batch-mode --quiet "${goals[@]}" \
        "$SONAR_MAVEN_PLUGIN" -Dopenfasttrace.skip=true \
        -Dsonar.host.url="$SONAR_URL" -Dsonar.projectKey="$PROJECT_KEY" \
        -Dsonar.projectName="$PROJECT_NAME" \
        -Dsonar.coverage.jacoco.xmlReportPaths="$PROJECT_ROOT/$UNIT_REPORT,$PROJECT_ROOT/$IT_REPORT" \
        -Dsonar.coverage.exclusions='**/net/skycomposer/sgc/testsupport/**,**/net/skycomposer/sgc/gateway/GatewayApplication.java' \
        -Dsonar.exclusions='**/generated-sources/**' \
        -Dsonar.issue.ignore.multicriteria=modulePackages,acceptanceGlue,namingFixtureConstant,namingFixtureType,jdbcTimeTypes,jdbcDeprecations,jdbcRefusals,applierSql \
        -Dsonar.issue.ignore.multicriteria.namingFixtureConstant.ruleKey=java:S115 \
        -Dsonar.issue.ignore.multicriteria.namingFixtureConstant.resourceKey='**/net/skycomposer/fixtures/naming/**' \
        -Dsonar.issue.ignore.multicriteria.namingFixtureType.ruleKey=java:S3577 \
        -Dsonar.issue.ignore.multicriteria.namingFixtureType.resourceKey='**/net/skycomposer/fixtures/naming/**' \
        -Dsonar.issue.ignore.multicriteria.modulePackages.ruleKey=java:S4032 \
        -Dsonar.issue.ignore.multicriteria.modulePackages.resourceKey='**/net/skycomposer/sgc/**/package-info.java' \
        -Dsonar.issue.ignore.multicriteria.acceptanceGlue.ruleKey=java:S2187 \
        -Dsonar.issue.ignore.multicriteria.acceptanceGlue.resourceKey='**/*AcceptanceTest.java' \
        -Dsonar.issue.ignore.multicriteria.jdbcTimeTypes.ruleKey=java:S2143 \
        -Dsonar.issue.ignore.multicriteria.jdbcTimeTypes.resourceKey='sgc-jdbc/src/main/java/**' \
        -Dsonar.issue.ignore.multicriteria.jdbcDeprecations.ruleKey=java:S1133 \
        -Dsonar.issue.ignore.multicriteria.jdbcDeprecations.resourceKey='sgc-jdbc/src/main/java/**' \
        -Dsonar.issue.ignore.multicriteria.jdbcRefusals.ruleKey=java:S4144 \
        -Dsonar.issue.ignore.multicriteria.jdbcRefusals.resourceKey='sgc-jdbc/src/main/java/**' \
        -Dsonar.issue.ignore.multicriteria.applierSql.ruleKey=java:S2077 \
        -Dsonar.issue.ignore.multicriteria.applierSql.resourceKey='**/PostgresqlLogApplier.java' \
        -Dsonar.qualitygate.wait=true -Dsonar.qualitygate.timeout=300) || {
        # A failed quality gate still uploads the analysis; the findings below explain it.
        echo "Maven/Sonar step reported a failure; listing findings." >&2
    }
}

report_findings() {
    local token="$1" issues hotspots
    issues="$(sonar_api "$token:" -- -G "$SONAR_URL/api/issues/search" \
        --data-urlencode "components=$PROJECT_KEY" --data-urlencode resolved=false \
        --data-urlencode ps=500)"
    hotspots="$(sonar_api "$token:" -- -G "$SONAR_URL/api/hotspots/search" \
        --data-urlencode "project=$PROJECT_KEY" --data-urlencode status=TO_REVIEW \
        --data-urlencode ps=500)"
    local issue_count hotspot_count
    issue_count="$(jq '.issues | length' <<< "$issues")"
    hotspot_count="$(jq '.hotspots | length' <<< "$hotspots")"
    echo "== SonarQube findings for $PROJECT_KEY: $issue_count open issue(s), $hotspot_count hotspot(s) to review =="
    jq -r '.issues[] | "\(.component | sub("^[^:]+:[^:]+:"; "")):\(.line // 0): \(.severity) \(.type) [\(.rule)] \(.message)"' <<< "$issues"
    jq -r '.hotspots[] | "\(.component | sub("^[^:]+:[^:]+:"; "")):\(.line // 0): HOTSPOT \(.vulnerabilityProbability) [\(.securityCategory)] \(.message)"' <<< "$hotspots"
    echo "Dashboard: $SONAR_URL/dashboard?id=$PROJECT_KEY"
    [[ "$issue_count" -eq 0 && "$hotspot_count" -eq 0 ]]
}

# The maintainability ratchet of ADR-54: the compared measures may not get worse than their committed baseline.
compare_maintainability() {
    local token="$1"
    sonar_api "$token:" -- -G "$SONAR_URL/api/measures/component" --data-urlencode "component=$PROJECT_KEY" \
        --data-urlencode "metricKeys=sqale_rating,sqale_debt_ratio,duplicated_lines_density,cognitive_complexity,ncloc" \
        | python3 -I "$PROJECT_ROOT/scripts/quality-ratchet.py" "$PROJECT_ROOT/doc/design/quality/sonar-baseline.json"
}

ensure_container_running
wait_until_up
token="$(analysis_token)"
ensure_project "$token"
run_analysis "$token"
status=0
report_findings "$token" || status=1
compare_maintainability "$token" || status=1
# The server's quality gate measures the whole version's new code, not the pull request's: it is reported, never gated.
gate="$(sonar_api "$token:" -- -G "$SONAR_URL/api/qualitygates/project_status" \
    --data-urlencode "projectKey=$PROJECT_KEY" | jq -r .projectStatus.status 2> /dev/null || true)"
echo "Server quality gate (whole version, reported only): ${gate:-unknown}"
# The scoped pre-merge check (scripts/local-ci.sh --affected) gates only the changed classes, or nothing when no
# production class changed, because its test run covers only the touched bounded contexts.
if [[ "${COVERAGE_GATE:-all}" == skip ]]; then
    echo "Coverage gate skipped: no production class changed (scoped check)."
elif [[ -n "${COVERAGE_CLASSES:-}" ]]; then
    "$PROJECT_ROOT/scripts/check-coverage.sh" unit || status=1
else
    "$PROJECT_ROOT/scripts/check-coverage.sh" all || status=1
fi
exit "$status"
