---
name: manage-issues
description: Manage GitHub issue changesets - create an issue in the ordered backlog (doc/backlog/NNN-<slug>.md), complete an implemented issue by moving it to doc/changesets/<version>/ under its actual GitHub number and recording it in doc/changes/changes_<version>.md (ADR-3), defer an issue, correct a GitHub number, resolve the entries of doc/design/open_issues.md into backlog issues and move them to doc/design/resolved_issues.md, or review the whole changeset for gaps before a pull request. Use when the user asks to add, create, plan, complete, defer, or renumber an issue, asks which issue is next, or when open issues must be resolved (always before work on a pull request).
argument-hint: "create <title> | complete <NNN>|<slug> as <GitHub number> | defer <GitHub number> | renumber <old> <new> | resolve open issues | review for gaps"
---

# Manage GitHub issue changesets

Each GitHub issue is described by one changeset file. There are two kinds of
numbers, and they are unrelated:

| File | Number | Heading |
|------|--------|---------|
| `doc/backlog/<NNN>-<slug>.md` | Backlog order: the lowest number is the next issue to implement | `# <Title>` |
| `doc/changesets/<version>/<NNN>-<slug>.md` | Actual GitHub issue number | `# GH-<N> <Title>` |

* An issue is implemented while its changeset is in `doc/backlog/`. A parent
  delivery index may use a numeric identifier such as `013`, while its
  independently executable ordered slices use `013a`, `013b`, and so on;
  suffixes sort immediately after their parent in lexical order. Only
  "complete" moves it to `doc/changesets/<version>/`, so that folder holds
  exactly the issues implemented for the release.
* **Never rename or renumber other backlog files.** A backlog identifier is
  permanent once assigned; gaps left after an issue moves to its resolved
  changeset stay, and its identifier is never reused. Renumber only when the
  user explicitly says "renumber" in the current request; implementation
  ordering and completion never imply that authority. Only the file of the
  issue being completed or deferred moves.
* **Dependency-closed acceptance criteria:** during every gap review, verify
  that every acceptance criterion and task can be implemented with only
  completed or earlier backlog issues. A criterion that requires functionality
  of a later issue is a planning defect: move it to that later owner, combine
  the issues, or split the delivery into independently executable slices.
  Prefer recursive decimal identifiers immediately beside the original
  issue—`037.1`, `037.2`, then `037.1.1`, `037.1.2` if needed. Shift existing
  integer identifiers only as a last resort. Apply this restructuring only
  when the user explicitly requests renumbering or confirms applying the
  finding. Never change the current GitHub issue number or its backlog
  identifier; remove its blocked criterion and place it with a later owner.
* The GitHub issue number comes only from the user, for example as a link
  `https://github.com/skyglass/domain-driven-composer/issues/<N>`. The user
  creates GitHub issues manually, and their numbers do not follow the
  backlog order. Never derive a GitHub number from a backlog number or the
  next free number. The exceptions are the `create-pr-for-backlog-issue`
  and `create-backlog-issue-and-pr` skills: when the user asks for them, they
  create the issue and use the number GitHub returns. Reading the issue the user named (`gh issue view <N>`)
  for its title and labels is fine; never create, edit, or close issues
  unless asked.
* `<slug>` is the title in lower-case kebab case and never changes. Issues,
  `PLAN.md`, and `doc/` refer to backlog issues as `` `<slug>` ``, never by
  backlog number, because backlog numbers shift.
* `<version>` is the root `pom.xml` version without `-SNAPSHOT`.
* Every changeset starts with the `orphan: true` front matter.

## Start and finish

Start from the facts: run `scripts/workflow-state.py` and use its JSON
(branch, issue and changeset, open tasks, planning audit, acceptance
evidence, previous merge, next backlog issue, recommendation) instead of
working the state out by reading (ADR-11). When this skill's request and
the recommendation disagree, say so before acting. Finish with the workflow
handoff of `doc/developer_guide.md` ("Workflow handoff").

## Relative links

Changesets link to `doc/` documents relatively, and the two folders are at
different depths: links start with `../` in `doc/backlog/` and with `../../`
in `doc/changesets/<version>/`. Fix them after every move between the two:

```shell
# backlog -> changesets/<version>
sed -i 's#](\.\./#](../../#g' doc/changesets/<version>/<file>
# changesets/<version> -> backlog
sed -i 's#](\.\./\.\./#](../#g' doc/backlog/<file>
```

## Which issue is next?

The issue `PLAN.md` names on its `**Next issues:**` line (the first of them still in the backlog); otherwise the lowest numeric identifier, and then its suffixes in
lexical order, among the issues whose `**Milestone:**` line says `OS-1` (maintainer, 2026-12-05: numbers never change, so
the milestone and the plan order the work); otherwise the lowest executable issue. Every issue carries one
`**Milestone:**` line under its heading: `OS-1`, `OS-2`, or `after OS-1`; it decides over any older mention in the
text. Report anything lower that the milestone does not need, as able to wait. Skip a
file whose heading says it is a non-executable delivery index or "(Deferred)". Report its
title and slug, and
whether its Dependencies are done.

## create `<title>`

The `create-backlog-issue` skill ("create backlog issue described by ...")
runs only
this section.

**Important:** when the user asks to add a new backlog issue, only add it to
the backlog. Do not start implementing it, not even as a follow-up step, and
do not invoke the `implement-issue` skill. Stop after the report in step 3
and wait for the user to ask for the implementation explicitly. Only
"create backlog issue and pr described by -- ..." (the
`create-backlog-issue-and-pr` skill) continues to the implementation.

1. Choose the slug and every name the issue introduces (endpoints,
   fields, glossary terms, entities, events, scenarios, trace items) with
   the `naming` skill (ADR-23). A general decision the issue introduces
   is added as a `proposed` ADR or constraint, and the issue gets the task
   to promote it with evidence (`AGENTS.md`, "Traceable decisions").
   Write `doc/backlog/<NNN>-<slug>.md`, with `<NNN>` one higher than the
   highest backlog number, with the heading `# <Title>` and the
   sections Goal, Design References, Scope, Out of Scope, Dependencies (as
   slugs or `GH-<N>`), Acceptance Criteria, Trace Targets, Tasks, and Split
   Points (when it can be split). Derive tasks from
   `doc/system_requirements.md`, `doc/design_index.md`, the referenced
   design chapters, the bounded context documents
   (`doc/design/domain/<context>/`: `model.md`, `glossary.md`,
   `entity_model_relationship.md`, `use_cases.md`, `feature.md`), the
   requirements and scenarios in `doc/design/domain/**/requirements/` (ADR-9).
   A new requirement goes into `requirement.md` of the context that owns it
   (or `doc/design/domain/requirements/` when none does), its `feature.md`,
   and the index in `doc/system_requirements.md`. Name in Design References
   the context models and specifications the issue changes, and put new
   terms, entities, events, and scenarios into their bounded context
   (`doc/design/domain/README.md`). Name new trace items as
   `Status: proposed` items (see "Staging Proposed Trace Items" in
   `doc/developer_guide.md`). New behavior is specified as Gherkin scenarios
   that are both Cucumber acceptance tests and OpenFastTrace items
   ("Traceable Specification by Example", `implement-issue`); a new
   scenario starts as `@pending`.
2. Do not renumber existing backlog files, even if the new issue should come
   earlier; tell the user, and let them decide.
3. Do not implement anything: no code, tests, requirement or design
   changes. Report the backlog number the issue got, then stop.

## resolve open issues

`doc/design/open_issues.md` lists only questions that no backlog issue owns
yet. It is technical debt and is kept empty. Decided questions live in
`doc/design/resolved_issues.md`; never keep an entry in `open_issues.md`
with a "resolved" status.

The PR skills (`create-pr-for-backlog-issue`, `create-backlog-issue-and-pr`)
run this section before any work on the pull request's changes, and any
other skill or request that adds an open question runs it too:

1. Read `open_issues.md`. If it has no entries, continue.
2. For each entry, explain the question, why it matters, the options, and
   a recommendation, and say which backlog issue should own it: an
   existing one (by slug) or a new one, with its proposed placement.
   Ask the user to confirm, one entry at a time if they prefer, and wait.
   Do not continue with the pull request until every entry is confirmed.
3. Apply the confirmed resolution: update the owning backlog issue, or
   create a new one with "create" (renumber only if the user agrees to the
   placement).
4. Move the entry to `resolved_issues.md`:
   * under "Decided in backlog issues" (or the section of the ADR or
     completed issue that decided it), with a one-sentence decision and
     the owning slug;
   * or, when the owning issue still has to decide it (for example a
     study), under "Handed over to backlog issues (decision pending
     there)", with the slug that decides it.
5. When a backlog issue that owns a pending entry decides it, move that
   entry to "Decided in backlog issues" with the decision.
6. Remove the entry from `open_issues.md`, keep links to
   `resolved_issues.md` correct, and run the trace and document check of the table "Which checks to run when"
   (`doc/developer_guide.md`).

New questions found during work go to `open_issues.md` only if they cannot
be handed to a backlog issue at once; they are then resolved by this
section before the next pull request continues.

## review for gaps

The user is not an expert in every area and relies on the review to bring
up what nobody asked for (for example idempotency keys for safe retries,
which were missing until the user asked for them). The review looks for two
things: **gaps** (something missing or wrong that will fail) and
**improvements** (something that works but could be better). The PR skills run this
section after "resolve open issues" and before any work on the pull
request's changes:

1. **Read the whole changeset:** `doc/system_requirements.md`, the design
   chapters, the ADRs, the context map and every bounded context model with
   its specifications, `doc/design/resolved_issues.md`, every completed
   changeset in `doc/changesets/`, every backlog issue in `doc/backlog/`,
   and what the previous merged pull request changed
   (`git log -p <previous merge>^..<previous merge>`), because an
   implementation often reveals what the plan missed.
2. **Check every area below** against the whole product, not only the
   current issue: is it covered by a requirement, a decision, or a backlog
   issue, and is that coverage still right after the previous pull
   request?
   * retries, duplicates, and idempotency; ordering and concurrency;
   * several instances (ADR-52): does the change still work, unchanged, when several gateway instances run? Is any
     cache or instance field the only source of truth, and does a change one instance makes reach the others? A
     single-instance solution names its path to several instances. Model each scenario with two instances acting at the
     same moment (starting, writing the same database, recording the same version, retrying), and give the issue an
     acceptance criterion with an integration test that runs them concurrently against the real system;
   * maintainability: is the proposed solution the one that is better in the long run, not only the fastest to build;
   * partial failures, crashes, recovery, durability, and data loss;
   * consistency between copies (peers, targets, views, replays);
   * security: authentication, authorization per resource, injection,
     secrets, data exposure in logs and errors, audit;
   * privacy and compliance: personal data, deletion, retention, export;
   * limits, backpressure, resource exhaustion (disk, memory,
     connections), and large inputs;
   * performance, scalability, and cost;
   * observability, alerting, and runbooks;
   * operations: backup and restore, upgrades and rolling deployments,
     compatibility of formats, APIs, and configuration between versions,
     migrations, runtime configuration changes;
   * dependencies on other systems being unavailable (configuration
     database, key service, Keycloak, targets, object storage);
   * time, clocks, time zones, and encodings;
   * isolation between producers, tenants, and targets;
   * the producer's experience: error codes, retry guidance, client
     support, API versioning and deprecation;
   * tests for failure cases, not only for the happy path; documentation
     for users and operators.
3. **Look for improvements** in the same reading:
   * suggestions that make the product simpler, safer, or easier to use
     and operate;
   * useful patterns from comparable systems (for example Kafka, database
     replication, transactional outbox, prepared statements) that the
     product is missing;
   * performance improvements of intake, journal, apply, and delegation
     (fewer round trips, batching, caching, compression, less work per
     record), with the expected effect;
   * performance of the build and the tests, especially the integration
     tests and CI: start-up time, shared containers, parallelism, skipping
     work that a change cannot affect, and the duration of every CI job
     (`gh run view --json jobs`).
4. **Report each finding** with: the gap, a concrete scenario that fails,
   why it matters, a proposed resolution (update a named backlog issue, a
   new backlog issue with its placement, or no action with the reason),
   and its severity. Report each improvement separately with: the
   suggestion, the expected benefit (measured or estimated), its cost, and
   where it goes. When nothing is found, say so and list the areas
   checked. Ask the user to confirm each finding, one at a time if they
   prefer, and wait; do not continue with the pull request until then.
5. **Apply the confirmed resolutions:** update or create backlog issues
   (renumber only if the user agrees to the placement); a finding that
   concerns the current issue goes into its changeset before the
   implementation. Record each decision in `resolved_issues.md` (a finding
   the user declines goes under "Considered and not pursued" with the
   reason, so it is not raised again; the same for declined
   improvements), and run the trace and document check of the table "Which checks to run when"
   (`doc/developer_guide.md`).

## complete `<NNN>` | `<slug>` as `<GitHub number>`

The last step of every implementation (see the `implement-issue` skill),
after all tasks are ticked and `./mvnw verify` passes. If the user has not
given the actual GitHub issue number, ask for it; do not guess. The changeset must have a passing `## Planning Audit` (ADR-12) and an
`## Acceptance Evidence` table whose rows are all `Verified` (ADR-13);
`WorkflowArchitectureTest` fails `./mvnw verify` after the move otherwise.

1. `git mv doc/backlog/<NNN>-<slug>.md doc/changesets/<version>/<GitHub NNN>-<slug>.md`,
   with `<GitHub NNN>` the GitHub number zero-padded to three digits.
   Change the heading to `# GH-<N> <Title>` and fix the links.
2. Run `scripts/project-files.py sync-changes`: it adds `* GH-<N>: <GitHub issue title>` to
   `doc/changes/changes_<version>.md` (the changes file of the current `revision`, ADR-3), in the
   section for the issue's GitHub label (Features when the label is unknown or GitHub cannot be asked), and keeps
   `doc/changes/changelog.md` in step. Check the line it wrote; move it by hand only when the label is wrong. Use `GH-<N>`; GitHub autolinks it. Keep the section order below and
   create a section only for its first entry. Add or adjust a `## Summary`
   bullet when the issue changes what users can do.

   | Section | Label |
   |---------|-------|
   | `## Summary` | free-text bullets for user-visible highlights |
   | `## Security Issues` | security fixes or vulnerable dependency updates (table: Dependency, Vulnerability, Affected, Fixed in) |
   | `## Documentation` | `documentation` |
   | `## Features` | `feature`, `enhancement` |
   | `## Bug Fixes` | `bug` |
   | `## Refactorings` | `refactoring` |
   | `## Dependency Updates` | generated by `scripts/project-files.py dependency-updates`; never written by hand |

3. Add `<Title> (GH-<N>)` to the done list in the "Delivery sequence" of
   `PLAN.md`.
4. Do not edit other backlog files: their `` `<slug>` `` references to this
   issue stay as they are.
5. Run `./mvnw verify` once more, and report the new path.

Every changeset in `doc/changesets/<version>/` must have a line in
`changes_<version>.md`; `scripts/project-files.py check` (run by `scripts/local-ci.sh`) fails otherwise.

## defer `<GitHub number>`

For a completed issue that will not make the current release: ask the user
for a free backlog number, `git mv` it to `doc/backlog/<NNN>-<slug>.md`, keep
its `# GH-<N>` heading (the GitHub issue exists), fix the links, remove its
line from `doc/changes/changes_<version>.md`, and remove it from the done list in
`PLAN.md`. Do not touch other backlog files.

## renumber `<old>` `<new>`

When the user says a completed issue has a different GitHub number:

1. Check that no file in `doc/changesets/*/` already uses `<new>`.
2. `git mv` the file to `<NNN new>-<slug>.md` and change its heading to
   `# GH-<new> <Title>`.
3. Replace `GH-<old>` with `GH-<new>` in `PLAN.md`, `doc/`, and other
   changesets, and `* GH-<old>:` with `* GH-<new>:` in
   `doc/changes/changes_<version>.md`.

> **Requirements, threats, and decisions (`AGENTS.md`):** no decision and no threat is created out of nowhere. A
> requirement (`req~`) lives in its bounded context, a product-wide one in `doc/design/domain/requirements/global/`, a
> security one that no context owns in `doc/design/domain/requirements/security/`; it covers its feature and needs
> `scn`, plus `dsn` and/or `thrt` when one covers it. A constraint (`constr~`) is a root item that covers nothing and
> needs `dsn`. A threat (`thrt~`, in the security assessment, ADR-163) covers what it endangers (a security
> requirement, a constraint, or an ADR) and needs `dsn`. A decision (`dsn~`, an ADR) covers at least one requirement,
> constraint, threat, or broader ADR, from the start, even while proposed; promoted to `draft`, it needs `utest` or
> `itest`, and `impl` only where production code carries it, never as a placeholder. Every covered item lists the covering type in its `Needs`, also a proposed ADR;
> ADR chains have no cycle (ADR-166). Behavior a client sees is always a requirement with scenarios; code and test tags never point at a `req~`.
