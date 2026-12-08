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

> **Requirements, threats, and decisions (`AGENTS.md`):** a requirement (`req~`) lives in its bounded context, a
> product-wide one in `doc/design/domain/requirements/global/`, a security one that no context owns in
> `doc/design/domain/requirements/security/`; it covers its feature and needs `scn`, plus `dsn` when a decision covers
> it. A constraint (`constr~`) and a threat (`thrt~`, in the security assessment, ADR-163) need `dsn`; a threat covers
> nothing. A decision (`dsn~`, an ADR) covers at least one requirement, constraint, or threat, never nothing. Behavior
> a client sees is always a requirement with scenarios, never only an ADR; code and test tags never point at a `req~`.
