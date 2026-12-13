---
name: read-this-chapter
description: Analyze a supplied book chapter or other substantial reference material with a Socratic review against the current OpenFastTrace evidence, domain model, and unresolved backlog; propose improvements and wait for the user's confirmation before applying them.
---

# Read This Chapter

Use this workflow when the user says "read this chapter", supplies a chapter
or substantial reference material, and asks for analysis or suggestions. It
is a focused form of `review-reference-material`: do not merely summarize
the source.

## Analyze

Read every relevant claim in the supplied material. Compare it with the
current repository evidence:

* OpenFastTrace requirements, constraints, and design decisions in
  `doc/system_requirements.md`, `doc/design/constraints.md`,
  `doc/design_index.md`, and the design chapters it references; inspect the
  existing implementation and test trace tags where they are evidence for a
  claimed behavior.
* The complete domain model: `doc/design/domain/README.md`, context map,
  shared kernel, global glossary, every bounded context's model, glossary,
  entity relationship model, use cases, and Gherkin specifications.
* The domain model against the Java code: the Code Mapping tables and the
  `sync-domain-model` skill. A suggestion that changes a domain concept also
  names the Java types and mapping rows it changes.
* Unresolved work only: `doc/backlog/`, `PLAN.md`, and
  `doc/design/open_issues.md`. Use resolved changesets and
  `doc/design/resolved_issues.md` only to understand decisions already made;
  do not reopen them without a concrete contradiction.

Review every name the material touches with the `naming` skill (ADR-23),
in the API, the domain model, the specifications, the trace items, and the
code. Conduct a Socratic review of every affected concept. Challenge its purpose,
assumptions, ownership, vocabulary, lifecycle, invariants, failure and
recovery paths, security, observability, ordering/concurrency, and
dependencies. Check that each proposed backlog slice is dependency-closed
and does not rely on later unresolved work.

## Report and confirmation gate

Report:

1. What is already covered, with the applicable trace IDs and unresolved
   backlog slugs.
2. Real gaps or inconsistencies in a table. Give each a short ID, source
   idea, concrete scenario, affected trace/domain/backlog artifacts, and a
   specific proposed change.
3. Useful suggestions that are not strict gaps, with benefit and cost.
4. Ideas not pursued and why.

For every proposed change, say whether it is a general decision; if so,
name the ADR or constraint (new or existing, with its trace ID) that will
record it, and the evidence that will enforce it (ArchUnit, a build check,
or tests), as "Traceable decisions" in `AGENTS.md` requires.

Do not edit the backlog, requirements, design, or resolved-issues record in
this workflow's analysis step. Ask the user to confirm the identified items
before applying any suggestion. After confirmation, follow
`review-reference-material`'s Apply section and the backlog numbering and
dependency-closure rules in `manage-issues`.

## Agents

* **Agents only with permission (maintainer, 2026-12-13):** never start a subagent or parallel agents on your own; ask the maintainer each time and start one only after an explicit yes. Do the work yourself otherwise.
