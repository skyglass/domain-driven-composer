---
name: review-reference-material
description: Analyze every piece of reference material the user adds (from a book, article, talk, or other project) against the OpenFastTrace requirements, the domain model (Gherkin specifications, glossary, entity-relationship diagram), and the backlog; report the gaps, and on confirmation add, change, split, or renumber backlog issues with the pre-merge numbering rules. Use whenever the user pastes reference material, quotes a book, or asks to review material and "add your suggestions" or "apply your suggestions".
---

# Review Reference Material

The user pastes architectural reference material, for example a chapter
or a passage from a book, and asks for suggestions. Analyze every piece of
information in it, not just its main topic. Do two checks.

## 1. Requirements and domain model check

Read the material and compare each idea with:

* the OpenFastTrace requirements: `doc/system_requirements.md`,
  `doc/design_index.md` and the design chapters it references (`dsn~`
  items), and `doc/design/quality_requirements.md`;
* the domain model (`doc/design/domain/README.md`): the context map, the
  shared kernel and global glossary, each bounded context's `model.md`
  (aggregates, invariants, lifecycles, events), `glossary.md`,
  `entity_model_relationship.md`, `use_cases.md`, and its Gherkin
  requirements and scenarios (`doc/design/domain/<context>/feature.md` and
  `requirements/<requirement>/<use-case>/scenarios.feature`, ADR-9),
  the global `entity_model_relationship.md`, and `use_cases.md`; decide
  which bounded context each idea belongs to;
* the ADRs in `doc/design/architecture_decisions.md`;
* the Java code, through the Code Mapping tables (`sync-domain-model` skill).

For each concept, ask whether it is already defined and whether its
meaning, lifecycle, ownership, state transitions, failure behavior, and
examples agree across requirements, scenarios, glossary terms, and
entities. A gap is a missing or inconsistent requirement, scenario, term,
entity, or relation, or a requirement without a scenario.

## 2. Backlog check

Compare each idea with the backlog (`doc/backlog/`), `PLAN.md`, the
resolved changesets (`doc/changesets/`), `doc/design/open_issues.md`, and
`doc/design/resolved_issues.md`. A gap is a behavior, failure case, or
constraint that no issue owns, or an acceptance criterion that the
material shows is wrong, incomplete, or placed in the wrong order.

## Report

1. List what is already covered, with the issue slugs and requirement IDs.
2. Propose only real gaps of both checks in one table, with short IDs
   (`GC1`, `GC2`, ...): the source idea, a concrete scenario, the affected
   requirements/specifications/glossary/entities, and the proposed backlog
   change (new issue, changed criterion, split, move, or renumber) with
   its identifier.
3. List what is not pursued and why, for example ideas that need extra
   infrastructure rejected by the ADRs.

Write the report as an inspectable argument, not a persuasive summary. Lead
with the decision or response wanted, then scope and material non-scope, then
the evidence. Distinguish source claims, repository facts, experiment results,
inferences, examples, and recommendations. Cite the supplied material and any
external source beside the claim it supports, including version, date,
conditions, and limitations when they matter. Report credible counterarguments
and uncertainty; a compelling example can illustrate impact but cannot replace
a requirement, test, measurement, or decision record.

"Add your suggestions" means propose and wait for confirmation. "Apply
your suggestions" means apply directly.

## Apply

* **Security:** a security idea in the material becomes a threat with its mitigation in the security considerations,
  or a gap in the report (`maintain-security-requirements`).

* **Gate first (ADR-39, `dsn~structure-only-when-it-pays-off~1`):** before applying any suggestion that adds a kind
  of item, a folder, a requirement split, or a marker scheme, answer its six questions in the report (precondition in
  the code, existing proof, gain, checked future claims, conventions, scope), and wait for the maintainer when one is
  "no" or "unclear". A method from another project is adapted to this project's layout, never copied with its
  folders or markers.

* **Decisions become trace items:** a confirmed suggestion that is a
  general technical or design decision (it applies beyond one issue) is
  added as an ADR (`dsn~...`) or constraint (`constr~...`) with
  `Status: proposed` and `Covers`, in the same change; the owning backlog
  issue gets the task to promote it and add its evidence (implementation
  tags, tests, an ArchUnit test or build check). Backlog text refers to the
  ID instead of restating the rule (`AGENTS.md`, "Traceable decisions").
* Fix requirement, design, Gherkin, glossary, and entity-model gaps in the
  backlog issue that owns them (specification work belongs to an issue,
  not to a silent document edit), unless the user asks to change the
  documents directly. Keep OpenFastTrace IDs stable unless their meaning
  changes.
* Add, change, split, or move backlog issues with the numbering rules of
  the pre-merge check (`merge-current-pr`, steps 5 and 7) and
  `manage-issues`:
  * a new independent issue gets the next free number;
  * a follow-up or slice goes at the earliest dependency-correct position
    as a recursive decimal identifier beside its relevant issue (`002.1`,
    `002.2`, then `002.1.1`); a deliberately split delivery may use
    suffix slices (`013a`, `013b`) after its delivery index;
  * every issue stays dependency-closed: no acceptance criterion needs
    functionality of a later issue; move such work to the later owner, or
    split or combine issues;
  * shift integer identifiers only as a last resort when no split, move,
    or combination removes the cycle, and only when the user explicitly
    says "renumber" or confirms that finding; never change the current
    GitHub issue number or the backlog identifier of the current PR's
    issue, and never reuse an identifier.
* Record the reviewed ideas in `doc/design/resolved_issues.md` (before
  `## Handed over to backlog issues`), naming the issue that owns each.
* When the material changes a consequential project choice, add or update its
  ADR/constraint with options, decision drivers, evaluation criteria,
  consequences, consultation, source limitations, and unresolved uncertainty.
  State any relevant conflict of interest or bias in the review record.
* Run `./mvnw -q -o verify -DskipUnitTests=true -DskipITs
  -DossindexSkip=true` and `git diff --check`,
  and fix every warning.
* Commit, push
  to the open pull request (or follow the user's instruction when none is
  open), and check its CI and warnings.

> **Requirements, threats, and decisions (`AGENTS.md`):** no decision and no threat is created out of nowhere. A
> requirement (`req~`) lives in its bounded context, a product-wide one in `doc/design/domain/requirements/global/`, a
> security one that no context owns in `doc/design/domain/requirements/security/`; it covers its feature and needs
> `scn`, plus `dsn` and/or `thrt` when one covers it. A constraint (`constr~`) is a root item that covers nothing and
> needs `dsn`. A threat (`thrt~`, in the security assessment, ADR-163) covers what it endangers (a security
> requirement, a constraint, or an ADR) and needs `dsn`. A decision (`dsn~`, an ADR) covers at least one requirement,
> constraint, threat, or broader ADR, from the start, even while proposed; promoted to `draft`, it needs `utest` or
> `itest`, and `impl` only where production code carries it, never as a placeholder. Every covered item lists the covering type in its `Needs`, also a proposed ADR;
> ADR chains have no cycle (ADR-166). Behavior a client sees is always a requirement with scenarios; code and test tags never point at a `req~`.
