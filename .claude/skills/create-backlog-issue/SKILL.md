---
name: create-backlog-issue
description: Add a new issue to the backlog as doc/backlog/NNN-<slug>.md with the next backlog number, and nothing else - no implementation, no GitHub issue, no branch, no pull request. Use when the user types "create backlog issue described by <description>" (also with "--" before the description) or asks to add, create, or plan a new backlog issue.
argument-hint: "described by <description>"
---

# Create a backlog issue

Add the issue to the backlog and stop. Let's go slowly: the user decides
later whether and how to implement it.

## Start and finish

Start from the facts: run `scripts/workflow-state.py` and use its JSON
(branch, issue and changeset, open tasks, planning audit, acceptance
evidence, previous merge, next backlog issue, recommendation) instead of
working the state out by reading (ADR-11). When this skill's request and
the recommendation disagree, say so before acting. Finish with the workflow
handoff of `doc/developer_guide.md` ("Workflow handoff").

## Steps

1. Run `manage-issues` "create" with the description: write
   `doc/backlog/<NNN>-<slug>.md`, with `<NNN>` one higher than the highest
   backlog number, and all its sections derived from the requirements and
   design. Never renumber other backlog files; if the issue should come
   earlier, say so and let the user decide.
2. Add a `**Security:**` line to the issue's Design: the documents of the security assessment it touches and the threats
   it must mitigate, or "none" (`maintain-security-requirements`).
3. Report the backlog number, the slug, and its Dependencies, then stop.

## Do not

* implement anything: no code, tests, requirement, or design changes;
* create a GitHub issue, a branch, a commit, or a pull request;
* invoke `implement-issue`, `create-pr-for-backlog-issue`, or
  `create-backlog-issue-and-pr`.

For the whole flow the user asks explicitly with "create pr for backlog issue
N" (`create-pr-for-backlog-issue`) or "create backlog issue and pr described
by -- ..." (`create-backlog-issue-and-pr`).

> **Requirements, threats, and decisions (`AGENTS.md`):** no decision and no threat is created out of nowhere. A
> requirement (`req~`) lives in its bounded context, a product-wide one in `doc/design/domain/requirements/global/`, a
> security one that no context owns in `doc/design/domain/requirements/security/`; it covers its feature and needs
> `scn`, plus `dsn` and/or `thrt` when one covers it. A constraint (`constr~`) is a root item that covers nothing and
> needs `dsn`. A threat (`thrt~`, in the security assessment, ADR-163) covers what it endangers (a security
> requirement, a constraint, or an ADR) and needs `dsn`. A decision (`dsn~`, an ADR) covers at least one requirement,
> constraint, threat, or broader ADR, from the start, even while proposed; promoted to `draft`, it needs `utest` or
> `itest`, and `impl` only where production code carries it, never as a placeholder. Every covered item lists the covering type in its `Needs`, also a proposed ADR;
> ADR chains have no cycle (ADR-166). Behavior a client sees is always a requirement with scenarios; code and test tags never point at a `req~`.
