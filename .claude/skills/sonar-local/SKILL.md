---
name: sonar-local
description: Run the local SonarQube analysis (scripts/sonar-local.sh) and fix every reported issue and security hotspot. Run only in the final pre-merge check (merge-current-pr, step 8), once every other check is green, and when the user asks.
argument-hint: "[--skip-build] [file or package to focus on]"
---

# Local SonarQube analysis and fix loop

Run this only in the final pre-merge check (`merge-current-pr`, step 8), once
every other check is green, never in the first scoped check or a recheck
(maintainer, 2026-12-10), and when the user asks for it. Sonar is deliberately not part
of `./mvnw verify`, `pom.xml`, or CI, because SonarCloud is not free for this
private repository.

## Run

1. Run `source scripts/testcontainers-env.sh && scripts/sonar-local.sh $ARGUMENTS`
   from the repository root (the integration tests need Docker). It needs
   JDK 25 (the build enforces it), podman or docker, network access for the first image pull, and runs without
   the command sandbox (it talks to `localhost:9000` and the container runtime).
   - First run creates container `ddc-sonarqube`, waits for
     startup (a minute or two), replaces the default admin password, and stores
     credentials in `~/.config/domain-driven-composer/sonar/` — never in the repo.
   - It builds with `./mvnw clean verify` (JaCoCo coverage), analyzes with the
     "Sonar way comprehensive" Java profile (closest to SonarCloud's default),
     waits for the quality gate, and prints each finding as
     `path:line: SEVERITY TYPE [rule] message`.
   - It then runs `scripts/check-coverage.sh`: unit test coverage must be at
     least 90% (every class below it is printed); integration test coverage is
     measured on its own and only reported.
   - Exit 0 = no findings and enough coverage, 1 = findings or too little
     coverage, 2 = setup failure.

Integration tests tagged `Slow` do not run here, so their coverage is not counted (ADR-34).
To avoid running the integration tests twice, use `--skip-build` after a passing `./mvnw verify` on the
same commit, and clean up afterwards with the `manage-test-docker` skill.

**When to run it, and on which build:** the table "Which checks to run when" of `doc/developer_guide.md`. Its
issues and duplication are valid on any build of the current sources; its coverage, and the coverage gate, only on a fresh
build of the current code (the recheck's `clean verify`), otherwise Sonar logs "coverage data is invalid".

## Fix

2. Fix every finding in the code it points to, keeping changes minimal and in
   the style of the surrounding code. Close coverage gaps with tests of the kind
   that is missing (see `implement-issue`, "Choosing unit or integration
   tests"); add a coverage exclusion only with the user's consent, in both
   `ddc-gateway/pom.xml` and `sonar.coverage.exclusions` in the script. Look up an unfamiliar rule on the
   dashboard URL the script prints (rule details explain the compliant form).
3. Do not suppress findings (`@SuppressWarnings`, `//NOSONAR`) or mark them
   "won't fix" without asking the user first; explain why the rule does not
   apply.
4. Keep OpenFastTrace tags on the methods/tests they annotate when renaming or
   moving code.
5. Re-run `scripts/sonar-local.sh --skip-build` after `./mvnw verify` until it
   reports 0 issues, 0 hotspots, and enough coverage, then run `./mvnw --batch-mode verify` so tests
   and requirement tracing still pass.

## Report

6. Summarize which rules were fixed where, and anything left for the user to
   decide. `scripts/sonar-local.sh --stop` stops the container when asked.

## Agents

* **Agents only with permission (maintainer, 2026-12-13):** never start a subagent or parallel agents on your own; ask the maintainer each time and start one only after an explicit yes. Do the work yourself otherwise.
