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

**Reference project:** Synchronize the backlog plan with the reference project's implemented issues first (`follow-the-reference-project`), and answer
design questions from its implementation before asking the maintainer.

1. Run `manage-issues` "create" with the description: write
   `doc/backlog/<NNN>-<slug>.md`, with `<NNN>` one higher than the highest
   backlog number, and all its sections derived from the requirements and
   design. Never renumber other backlog files; if the issue should come
   earlier, say so and let the user decide.
2. Add a `**Security:**` line to the issue's Design: the documents of the security assessment it touches and the threats
   it must mitigate, or "none" (`maintain-security-requirements`).
3. When the issue adds or changes a stored element (an aggregate, field, command, event, version, channel, or business
   process), list those elements in its Design with step 1 of `regenerate-the-domain-model`
   (`derive-the-domain-model-from-acceptance-criteria`), without writing them; name an upgrade by expand and contract
   when the element is deployed (`upgrade-a-deployed-domain-model`).
4. Report the backlog number, the slug, and its Dependencies, then stop.

## Do not

* implement anything: no code, tests, requirement, or design changes;
* create a GitHub issue, a branch, a commit, or a pull request;
* invoke `implement-issue`, `create-pr-for-backlog-issue`, or
  `create-backlog-issue-and-pr`.

For the whole flow the user asks explicitly with "create pr for backlog issue
N" (`create-pr-for-backlog-issue`) or "create backlog issue and pr described
by -- ..." (`create-backlog-issue-and-pr`).

> **Requirements, threats, and decisions (`AGENTS.md`):** every trace item traces upward and carries its evidence
> (ADR-166, `TraceRulesArchitectureTest`): a decision covers what it serves, a threat what it endangers (ADR-163), a
> constraint nothing; a covered item lists the covering type in its `Needs`; a draft ADR needs `utest` or `itest`, and
> `impl` only where production code carries it. Requirements file by ADR-9; behavior a client sees is a requirement
> with scenarios, and code and test tags never point at a `req~`.

## Agents

* **Agents only with permission (maintainer, 2026-12-13):** never start a subagent or parallel agents on your own; ask the maintainer each time and start one only after an explicit yes. Do the work yourself otherwise.
