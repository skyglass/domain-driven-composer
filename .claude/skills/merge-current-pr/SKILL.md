---
name: merge-current-pr
description: Gate a user-requested merge of the current PR on completed acceptance criteria, resolved changeset handling, a Socratic review of the next backlog issue, and a green local CI pipeline.
---

# Merge Current Pull Request

Use only when the user explicitly asks to merge the current PR. The user
performs the GitHub merge; this workflow prepares and verifies it.

## Start and finish

**Reference project:** Synchronize the backlog plan with the reference project's implemented issues first (`follow-the-reference-project`), and answer
design questions from its implementation before asking the maintainer.

Start from the facts: run `scripts/workflow-state.py` and use its JSON
(branch, issue and changeset, open tasks, planning audit, acceptance
evidence, previous merge, next backlog issue, recommendation) instead of
working the state out by reading (ADR-11). When this skill's request and
the recommendation disagree, say so before acting. Finish with the workflow
handoff of `doc/developer_guide.md` ("Workflow handoff").

1. Identify the open PR, its branch, linked GitHub issue, and corresponding
   current backlog changeset. Read its acceptance criteria, tasks, trace
   targets, implementation, tests, and PR checks.
   If a required Maven validation cannot open its normal local-repository
   lock before validation starts, inspect for an active Maven process first.
   When none owns it, retry the same command with normal filesystem access;
   do not delete lock files, modify Maven cache contents, or replace the
   cache with a partial copy. Record this as a sandbox-environment resolution,
   not a project warning.
2. **Security audit:** the security assessment answers the PR's change, every threat it touches is a `thrt~` item that a
   decision covers, every mitigating decision it implemented is `draft` with its tests, the branch has no secret (gitleaks), and Grype and
   Sonar's security findings are fixed, each fixed or open finding recorded as a threat with its decision (ADR-168),
   and, when the PR touches an exposed interface, the OWASP review is run again for its categories (ADR-167,
   `maintain-security-requirements`).
   Check that every general decision the PR made or applied is an ADR or
   constraint with a trace ID and, when implemented, its evidence (ArchUnit
   test, build check, or tests), that every decision and threat it added
   traces upward to a requirement, constraint, or ADR, and that every covered
   item lists the covering type in its `Needs` (ADR-166); a decision that exists only in backlog
   text or a skill is a gap (`AGENTS.md`, "Traceable decisions").
   Verify each acceptance criterion with concrete code, test, and trace
   evidence: check every row of the changeset's `## Acceptance Evidence`
   (ADR-13) against the code, the test, and the trace instead of reading
   the criteria again, and fill in a missing table. If every criterion is met, complete the issue using
   `manage-issues` "complete": move it to `doc/changesets/<version>/` under
   its actual GitHub number, update `doc/changes/changes_<version>.md` and
   `PLAN.md`, run the required validation, commit, and push it to the PR.
3. If any criterion is not met, do not merge. State each missing behavior,
   its failing scenario, and a concrete implementation suggestion. Wait for
   the user's confirmation before changing scope or implementation.

   Do not answer only that the PR cannot merge. Lead with a numbered list of
   the suggested changes that would make it merge-ready, grouped by the
   unmet acceptance criteria and workflow gates. For every suggestion name
   the affected artifact, the behavior or evidence to add, and the
   validation that proves it. Then wait for the user's confirmation before
   applying those changes.
4. Identify the next executable backlog issue. Perform a Socratic gap review:
   challenge its stated assumptions, dependencies, ordering, failures,
   retries, recovery, security, observability, operations, and every
   acceptance criterion. A criterion must not require functionality from a
   later issue and must be sufficient for all later issues that depend on it.
   Add the `product-discovery` review of the next issue's plan (outcome, risks, usability, measurement), and for an
   OS-2 issue the review of `question-the-architecture-against-the-quality-goals`.
   Record the result in the next issue's changeset as its `## Planning
   Audit` (ADR-12, gates as in `implement-issue` step 2), `Overall: FAIL`
   while a REQUIRED gate fails, so that the implementation starts from it.
5. Report every gap with a scenario, consequence, and proposed owner. Wait
   for the user's confirmation. Apply confirmed corrections by moving the
   criterion to its existing later owner, combining issues, or splitting into
   recursive decimal slices (`037.1`, `037.2`, then `037.1.1`, `037.1.2`).
   Shift integer backlog identifiers only if no other correction can remove
   the dependency cycle. Never change the current GitHub issue number or its
   backlog identifier merely to restructure later work.
   **Keep the pull request to its own work (maintainer, 2026-12-12):** the reviews of steps 6 and 7 fix in this pull
   request only what is wrong in its own code and documents; every correction of the plan or of earlier work goes into
   the backlog, in one documentation commit, instead of being applied here.
6. Only after the completed current issue and confirmed next-issue review are
   both clean, review the whole remaining implementation plan and every
   resolved changeset. Use the knowledge acquired from completed work—its
   decisions, failure cases, constraints, and implementation evidence—to
   challenge every later plan step for missing gaps, conflicts, or unmet
   prerequisites. Report concrete scenario-based suggestions and wait for
   user confirmation before changing the plan.
7. Audit already implemented areas with a Socratic consistency review.
   First read the entire documentation corpus: system requirements, design
   index and every referenced design chapter, ADRs, resolved changesets,
   backlog, plan, developer/operator guides, specifications, experiments,
   risks, security, deployment, the domain model (context map, shared
   kernel, and every bounded context's `model.md`, `glossary.md`,
   `entity_model_relationship.md`, `use_cases.md`, and specifications), and the global
   glossary and entity-relationship diagram. Compare OpenFastTrace requirements, designs,
   and test evidence with those documents and the Gherkin specifications.
   For every established concept, ask whether its meaning,
   lifecycle, ownership, state transitions, failure behavior, trace links,
   and examples agree across all artifacts. Walk the PR's scenarios through the
   reconciliation sequence of `implement-issue` (`reconcile-domain-model`,
   `reconcile-diagrams`, `reconcile-acceptance-tests`), and compare `doc/design/domain` with the
   Java code with the `sync-domain-model` skill, including its review of what
   the test cannot see, and check the structure with the
   `design-domain-architecture` skill, including the building-block markers of the PR's types (jMolecules and the
   DDD-named markers of `io.github.skyglass.ddc.ddd`, ADR-42) and a green `JMoleculesArchitectureTest`. Report each gap with a concrete
   failing scenario and a proposed follow-up backlog issue. Wait for user
   confirmation. Place a confirmed follow-up at the earliest
   dependency-correct position using recursive decimal identifiers beside its
   relevant issue (`002.1`, then `002.1.1` when recursively split); split or
   move affected later work under the established rules, shifting integer
   identifiers only as a last resort.
8. **Before any test runs, the test plan:** check the list of new and changed classes against `implement-issue`, "Plan
   the tests before the first run": every domain class with a business rule has its Cucumber domain acceptance test with
   preconditions and postconditions, every use case its integration acceptance scenarios (one use case, one transaction),
   every domain process with several use cases its component acceptance test, every adapter its integration test and the technical unit
   tests its logic needs, every stand-in its contract test (`implement-issue`, "Every test has a job"); add what is missing first, aiming at about 95% unit coverage of the
   changed classes, well above the gate's 90%, so the coverage gate and Sonar pass the first time instead of after a
   second round of tests and duplicate runs (maintainer, 2026-12-05).
   **The scoped check is the pre-merge check:** `scripts/local-ci.sh --affected`, run once, by the table "Which
   checks to run when" of `doc/developer_guide.md`. It runs the tests of the bounded contexts the pull request touched
   (everything when shared code outside a context changed), without `Slow` tests, the architecture, layout, and catalog
   tests, the smoke set, the trace, the coverage gate of the changed classes, and Grype; the Daily CI runs the
   rest, and a red daily run is fixed first.
   * **A failed step:** see every finding on the same build first (the other late steps: coverage gate, Grype,
     no Sonar), fix them all in one round, then the targeted recheck of the table, never
     the whole scoped check again; use the table's exact recheck command.
   * **Evidence:** a check passes only with the evidence the table names (tests, classes, packages, and files counted
     above 0, a fresh build); report those numbers with the result.
   * **Time budget (`AGENTS.md`):** about 7 minutes; at 10 or more, warn the user with the measured time, the slowest
     steps and tests, and suggested actions, and shorten the runs only after the user confirms.
   * **Grype** (`.grype.yaml`, fail on `high`): a finding blocks the merge until an update fixes it or, when not
     exploitable, it is ignored with a reason and a "Revisit when" condition; review the ignored vulnerabilities and
     blocked updates and remove what lost its reason.
   * **Sonar, only in the final pre-merge check of the table "Which checks to run when" (`doc/developer_guide.md`)** (`sonar-local` skill), once every other check is green: fix every issue and
     security hotspot of the PR's code in one round, then the recheck and Sonar once more; the quality gate and the
     maintainability ratchet (ADR-54) pass; never suppress a finding without the user's agreement.
   * **Documentation or skills only:** the trace and document check of the table instead (no Grype, no Sonar).
   * **`Slow` tests:** only when the user asks (`scripts/local-ci.sh --slow --sonar`); otherwise name the slow tests the
     change may affect (table of slow tests in `doc/developer_guide.md`) and look at the latest `Daily CI result` run.
   * **Docker, warnings, cleanup:** as in `implement-issue` step 6: no concurrent runs, Docker restarted only after a
     Testcontainers port failure, every warning fixed or confirmed, `manage-test-docker` afterwards. Push every fix to
     this pull request.
9. Only after the completed current issue, next-issue review, confirmed
   plan-wide review, implemented-area consistency audit, and local CI
   pipeline are all clean, report that the PR is ready for the user to
   merge, starting with what a persona can do now (the PR's section of that name). Never merge the PR
   yourself unless the user explicitly authorizes that action.
10. **After the PR is merged into `main`** (by the user, or by you with the
    user's explicit authorization): switch to `main` and fast-forward it
    (`git switch main && git pull --ff-only`), delete the merged branch locally and on origin with the
    `clean-merged-branch` skill. Then, and only after the merge reached `origin/main`, start the next
    executable backlog issue ("Which issue is next?" in `manage-issues`), the one whose
    gap review step 4 already confirmed, with `create-pr-for-backlog-issue`: create its GitHub issue, branch, and
    pull request at once, with no changes on the branch (its step 3).

## Agents

* **Agents only with permission (maintainer, 2026-12-13):** never start a subagent or parallel agents on your own; ask the maintainer each time and start one only after an explicit yes. Do the work yourself otherwise.
