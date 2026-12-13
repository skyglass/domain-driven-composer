---
name: create-pr-for-backlog-issue
description: Create the GitHub issue for an existing backlog changeset (doc/backlog/NNN-<slug>.md), implement it on branch issue<N>, move the changeset to doc/changesets/<version>/ under GitHub number N, and open a pull request that the user merges manually. Use when the user types "create pr for backlog issue N" or "create pr from backlog issue N", or asks to create a GitHub issue and a PR for a backlog issue.
argument-hint: "<backlog number or slug>"
---

# Create a pull request for a backlog issue

**Only when the user asks for this flow, or after a merge reached `origin/main` (`merge-current-pr`, step 10).** Otherwise keep
work on the current pull request: never open another GitHub issue, branch, or pull request on your own, also not for related
work you find (`AGENTS.md`).

One backlog changeset becomes one GitHub issue, one branch, and one pull
request. Folder layout and numbering follow the `manage-issues` skill, the
implementation follows the `implement-issue` skill. The
`create-backlog-issue-and-pr` skill first writes a new backlog changeset and
then runs these same steps.

When the user asks for this workflow, create both GitHub resources: create
the GitHub issue first unless they named an existing issue, then create the
pull request. Do not stop after only creating the branch, documentation, or
one of the two resources.

**Never merge the pull request.** The user reviews and merges it manually.
Do not push to `main`.

## Start and finish

Start from the facts: run `scripts/workflow-state.py` and use its JSON
(branch, issue and changeset, open tasks, planning audit, acceptance
evidence, previous merge, next backlog issue, recommendation) instead of
working the state out by reading (ADR-11). When this skill's request and
the recommendation disagree, say so before acting. Finish with the workflow
handoff of `doc/developer_guide.md` ("Workflow handoff").

## Steps

**Reference project:** Synchronize the backlog plan with the reference project's implemented issues first (`follow-the-reference-project`), and answer
design questions from its implementation before asking the maintainer.

1. **Find the changeset** `doc/backlog/<NNN>-<slug>.md` by backlog number or
   slug. Check its Dependencies as in `implement-issue` step 1.
2. **Create the GitHub issue**, unless the user names an existing one:
   * title: the changeset heading without `#`;
   * label: `documentation` for documentation-only changesets, `feature`
     for new behavior, `refactoring` for internal changes, `bug` for
     fixes (see the label table in `manage-issues` "complete");
   * body: the changeset's Goal, Acceptance Criteria, Tasks, and a last
     line naming the changeset path. Do not use relative links: they break
     on GitHub.

   `gh issue create --title "<Title>" --label <label> --body-file <file>`
   prints the issue URL. Its number `N` is the actual GitHub number. This
   is the one case where the GitHub number does not come from the user.
3. **Branch and pull request at once, with no changes:** `issue<N>` from the latest `origin/main`, and open the pull request before
   any work, so that the issue, branch, and pull request exist from the start. GitHub needs a commit to open one, so it is empty:

   ```shell
   git fetch && git switch -c issue<N> origin/main
   git commit --allow-empty -m "Start <issue title>"
   git push -u origin issue<N>
   gh pr create --base main --title "<issue title>" --body "<Goal, and Closes #<N> as the last line>"
   ```

   All later work goes to this pull request.

   **Then always check the previous issue:** the changeset of the issue merged before this one must be in
   `doc/changesets/<version>/`, not in `doc/backlog/`, with its line in `doc/changes/changes_<version>.md` and `PLAN.md`. If it is not,
   complete it with `manage-issues` "complete" as this pull request's first change, and report it.
4. **Resolve open issues first** with `manage-issues` "resolve open
   issues": every entry of `doc/design/open_issues.md` is resolved with the
   user, by a confirmed new or updated backlog issue, and moved to
   `doc/design/resolved_issues.md` before any further work on the pull
   request's changes. Stop and wait for the user's confirmation; do not
   accumulate open issues. The resulting documentation changes are part of
   this pull request.
5. **Review for gaps and improvements** with `manage-issues` "review for
   gaps": read the whole changeset (requirements, design, ADRs, completed
   changesets, all backlog issues, and what the previous merged pull
   request changed), check every listed area, report each missing piece
   with a scenario and a proposed resolution, and each improvement
   (suggestions, missing patterns, performance of the product and of the
   integration tests and CI) with its benefit and cost. Stop and wait for the user's confirmation of
   every finding; apply the confirmed ones (backlog issues, the current
   changeset, `resolved_issues.md`) before any further work. The resulting
   documentation changes are part of this pull request.
6. **Implement** with the `implement-issue` skill, through its reconciliation sequence (scenarios with the issue, domain
   model and diagrams, acceptance tests red first, then the code). `./mvnw verify` must
   pass. A question that comes up during the implementation is either
   handed to a backlog issue with the user's confirmation, or added to
   `open_issues.md` and resolved as in step 4 before step 7.
7. **Complete** with `manage-issues` "complete" as `N`: the changeset moves
   to `doc/changesets/<version>/<N zero-padded>-<slug>.md` with heading
   `# GH-<N> <Title>`, and `doc/changes/changes_<version>.md` and `PLAN.md`
   are updated. Run `./mvnw verify` again.
8. **Commit** with the issue title as the subject and a short body on what
   changed. Split large changes into reviewable commits along the
   changeset's Split Points.
9. **Push** with `git push origin issue<N>` and **update the pull request**
   of step 3: title = the issue title. Its Markdown body has a concise,
   human-readable `## Summary` of the implemented behavior, for an OS-1 issue a `## What a persona can do now` section
   of two to five lines that demo the outcome (Product Discovery Agent), and a factual
   `## Validation` section naming the checks actually run. The final line is
   the standalone closing reference `Closes #<N>`. Never paste raw command
   output, agent transcripts, or generated logs into the title or body. Read
   the PR with `gh pr view`, correct its metadata if needed, and only
   then start the build-check loop.
10. **Check the PR build** as described in "Check the PR build" below: fix
   every failure until all checks are green, then fix the warnings of the
   green run.
11. **Report** the issue and PR links and the final check status, and stop.
   Leave merging to the user. After the merge, the `clean-merged-branch` skill
   deletes the branch.

## Check the PR build

**GitHub Actions does not run on pull requests for now (ADR-34).** `ci-build.yml` is disabled, and `daily-ci.yml` runs it once a
day on `main`. So the check of a pull request is `scripts/local-ci.sh --affected`, the scoped equivalent of step 7 below, with Sonar only in
the final pre-merge check:
run it on the branch, fix every failure and warning, and report its result, instead of steps 1 and 2. It skips integration tests
tagged `Slow`, also those of the touched contexts, which the daily build runs; add `--slow` only when the user asks.

**Keep the checks efficient (maintainer, 2026-11-30):** slow checks belong to the Daily CI, so monitor it instead of rerunning the
pipeline for a small change. While implementing, run only the new or changed tests; then run the scoped check once, without first
running the same tests separately. Restart Docker only after a Testcontainers port failure, not before every check. After a
fix found by the scoped check, follow the table "Which checks to run when" of `doc/developer_guide.md`: see every finding
on the same build first, fix them all in one round, then run the targeted recheck, never the whole scoped check again. When the change may affect one, say so in your report, name it, and
suggest running it in addition (`doc/developer_guide.md`, table of slow tests). For documentation-only changes, step 8 is enough.
The steps below still apply to the daily run, and whenever `ci-build.yml` is enabled again.

### GitHub CLI connectivity

When `gh` reports a connectivity, DNS, or TLS error in Codex's restricted
sandbox, retry the identical command once with normal filesystem and network
access (`require_escalated`) through the tool approval prompt. Do this before
treating GitHub as unavailable or using the local-CI fallback. A successful
retry means GitHub is available and the workflow continues normally; never
put secrets on a command line.

Every skill that opens or updates a pull request ends with this loop. A
pull request is only handed over with a green build.

1. **Wait for the checks:** `gh pr checks <PR> --watch --interval 60`
   (run it in the background or check back later; CI takes several
   minutes, the integration tests the longest). The job `build` needs all
   the others.
2. **On a failure, find the cause:** `gh pr checks <PR>` names the failing
   job; `gh run view <run-id> --log-failed` shows its log. Read the first
   error, not only the summary.
3. **Reproduce locally** with the same command as the job (see
   `.github/workflows/ci-build.yml`), for example `./mvnw verify`, or the integration tests with
   `source scripts/testcontainers-env.sh`. Jobs on another Java
   version (`next-java-compatibility`) need that toolchain or a careful reading of
   the log.
4. **Fix the cause** on the same branch, keeping the fix within the pull
   request's purpose; run the targeted recheck of the table "Which checks to run when" (`doc/developer_guide.md`);
   commit with a subject that
   names the fix (for example `Fix ModularityTest on Java 27`); push. Then
   go back to step 1.
5. **Never make a check green by weakening it:** no skipped or `@Disabled`
   tests, no new `excludes`, no lowered thresholds, no removed CI steps,
   unless the user agrees. A failure caused by infrastructure (for example
   a runner or registry outage) may be re-run once with
   `gh run rerun <run-id> --failed`; say so in the report.
6. **Stop and ask the user** when the fix needs a decision or is outside
   the pull request: a missing secret or permission, a failing check on
   `main` as well, an external outage that persists, or a change of scope.
7. **When GitHub cannot start jobs:** a billing or spending-limit block,
   runner outage, or other provider-side failure is not a project failure and
   must not end the check loop. Run the local CI equivalent before handoff:
   requirement tracing; workflow linting with zizmor; JDK 25 unit tests and
   unit coverage; Docker-backed integration tests and integration coverage;
   the JDK 27 compatibility build; the Maven Enforcer and dependency checks;
   ArchUnit and module-boundary tests; package creation and a Grype scan,
   followed by the review of the ignored vulnerabilities of `.grype.yaml`.
   Install a
   missing local tool or runtime when possible. Capture the output of every
   command and scan it for `[WARNING]`, `WARNING:`, `warning:`, and
   `SLF4J(W)`. Fix every warning and rerun the affected check; never make a
   local run appear clean by filtering output or lowering log levels. Report
   a check as unavailable only when its prerequisite cannot be installed,
   naming that prerequisite and the provider-side block.
   Before installing JDK 27, Grype, or zizmor, search for an existing copy in
   the repository's `.tools/`, `$HOME`, and `/tmp`, then use the discovered
   executable for that session. Do not record machine-specific paths in the
   repository. A JDK used with Maven must also be registered in Maven's user
   toolchains file.
8. **For documentation-only changes:** when the diff contains only
   documentation or agent/Claude skill Markdown, run
   `./mvnw -q -o verify -DskipUnitTests=true -DskipITs
   -DossindexSkip=true` and `git diff --check`
   instead of the full local CI matrix. The Maven command runs OpenFastTrace
   and Maven documentation/build checks without unrelated CI checks. Read the
   complete output and fix every warning or failure. For non-documentation
   changes, follow that change's normal workflow; run the full local CI
   fallback only for a GitHub Actions billing/provider block or when the user
   explicitly requests it.
   Execute every added or changed unit test locally before handoff. Execute
   every added or changed integration test locally against the local
   Docker daemon after sourcing `scripts/testcontainers-env.sh`; do not rely
   only on CI for either.
9. **Fix the warnings of the green run:** when every check is green, read
   the warnings of each job, not only of the failed ones:
   `gh run view <run-id> --log | grep -E "\[WARNING\]|WARNING:|warning:|SLF4J\(W\)"`,
   and compare them with a local `./mvnw verify` (most also appear there).
   * Fix every warning the project causes: build configuration (plugin
     versions, repositories, skipped goals), dependencies (missing or
     superfluous ones, logging bindings), JVM options (for example native
     access, dynamically loaded agents), and test output (expected log
     messages are captured and asserted, not printed).
   * Never hide a warning by lowering a log level or filtering the output;
     fix its cause, or explain why it stays.
   * Warnings from outside the project (for example the `hint:` lines of
     `git init` in `actions/checkout`) are listed in the report, not fixed.
   * Push the fixes, and go back to step 1: the run must be green again and
     have no project warnings left.
    Clean up afterwards with the `manage-test-docker` skill.
10. **Report** the final status of every check, every fix that was pushed,
   and the warnings that remain with their reason.

## Agents

* **Agents only with permission (maintainer, 2026-12-13):** never start a subagent or parallel agents on your own; ask the maintainer each time and start one only after an explicit yes. Do the work yourself otherwise.
