---
name: maintain-end-to-end-scenarios
description: Keep the business processes, the persona end-to-end scenarios, and their tests the same - split a process into a global process and the domain processes it references, add a process with its BPMN diagram and scenario, add a pending test, implement a pending test, and fix what EndToEndScenarioArchitectureTest reports. Use when adding or changing a process in doc/design/processes or doc/design/domain/<context>/processes, a scenario in doc/end_to_end_testing_scenarios.md, or a test in EndToEndScenariosIT, and when that architecture test fails.
---

# Maintain End-to-End Scenarios

Decisions: ADR-31 (`dsn~persona-end-to-end-tests~1`) and ADR-33 (`dsn~global-and-domain-processes~1`). One global process has one scenario, and one scenario has one test.
`EndToEndScenarioArchitectureTest` fails the build when they disagree.
The repository pre-commit synchronization hook runs this test, the
actor/process/use-case and scenario-layout synchronizers, and root
OpenFastTrace whenever a process, scenario, specification, or its evidence
changes. Stage the linked documents and tests together.

This workflow owns persona-level global processes and their end-to-end tests.
Architecture, resilience, security, performance, migration, and other
technical/non-functional tests are narrow evidence for the relevant `req`,
`constr`, or `dsn`; they are not persona scenarios.

| Artifact | Place |
|---|---|
| Global process, with a diagram | `doc/design/processes/P<NN>-<slug>.md`, listed in its `README.md` |
| Domain process (a sub-process of a global process, or a complete process of one context on its own), with a diagram | `doc/design/domain/<context>/processes/S<NN>-<slug>.md`, listed in `doc/design/processes/README.md`. It has no end-to-end scenario; when it runs several use cases, its component acceptance scenarios are in `S<NN>-<slug>.feature` beside it (`implement-issue`, "Every test has a job") |
| Scenario | `### E2E-<NN>: <title>` in `doc/end_to_end_testing_scenarios.md` |
| Test | a method in `EndToEndScenariosIT`, with `@EndToEndScenario` |

## Split into global and domain processes

| | Global process | Domain process |
|---|---|---|
| Describes | An actor's goal, from the first step to the result | One piece of work inside one bounded context |
| Place | `doc/design/processes/` | `doc/design/domain/<context>/processes/` |
| Crosses contexts | Yes, and it holds every handoff between them | Never. It starts from a command or an event, and ends with an event or a refusal |
| References | Domain processes, as call activities | Other domain processes of its own context. Never a global process, and never another context's process |
| Words | The global glossary and the actors | Its context's `glossary.md`, and its steps are that context's use cases |
| Proven by | Its end-to-end scenario | Its context's Cucumber specifications, and the scenarios of the global processes that call it |

To split a process:

1. List its steps, and write beside each the context that owns it, by `doc/design/domain/context_map.md`. A step a person or an outside system does has no context.
2. Each run of steps of one context, with a branch or more than one task, becomes a domain process in that context's folder. A step that runs a use case always becomes a domain process of the use case's context, even with one task: a global process runs no use case itself (ADR-10). Another single task with no branch, such as an actor's manual work, stays a task of the global process.
3. The global process keeps only the actors' steps, the handoffs (messages and published events), the decisions between contexts, and a call activity for each domain process; it names no use case in its `## Use Cases` section, which says `None`. A process inside one context still has a thin global process, because that is what a persona's scenario follows.
4. If a domain process would need another context's step, it is not one process: cut it there, and move the handoff up to the global process.
5. Link both ways: the global process links each call activity to `../domain/<context>/processes/S<NN>-<slug>.md`, and the domain process names its callers under "Called by". Update the "Sub-Processes" table of `doc/design/processes/README.md`.

`S<NN>` numbers are unique across all contexts and never change, so a reference names one process wherever its file lives.

A planned context has no folder until its first code, because `DomainModelSynchronizationArchitectureTest` requires a module for each folder (ADR-68). Until then its domain process stays in `doc/design/processes/` with its `S<NN>` number, and moves with that first code.

No test checks this split: apply it when writing a process, and in reviews.

## Add a process

1. Apply `.agents/skills/design-readable-diagrams/SKILL.md`, then split it as above. Draw the diagram in Mermaid with the classes and notation of `doc/design/processes/README.md`: a lane per actor with its icon, BPMN's events, tasks, call activities, and gateways, and a condition on each branch of a gateway. Include the actors table in the file. Name the audience and the outcome or decision they are to validate; a global process is a persona-level overview, and a domain process is one context's detail. Do not mix those levels in one diagram.
2. Render it and look at the picture. A diagram that parses can still show a wrong flow, and a structural check cannot see that.
3. Name each use-case step in the domain process's `## Use Cases` table, with the use case exactly as `use_cases.md`
   names it; that table is the only link from a use case to its processes (`ActorProcessUseCaseArchitectureTest`), and
   `use_cases.md` does not repeat it. Link the global process and its domain-process call activities both ways. Keep actor, event, and use-case names identical to the glossary and Gherkin scenario, so a reader can follow the drill-down without inferring identity from a colour or position. Use a minimal, explained palette; preserve whitespace between lanes; and keep task and gateway labels short. Avoid nested boxes and crossing flow lines by separating unrelated paths or making them call activities. Put long explanations, data details, and alternatives in the actors table, scenario, or linked text rather than inside a task. No outcome, exception, or flow type may rely on colour alone: use the BPMN event/gateway notation and labels as well, with high-contrast styles. Include a concise legend when notation is not self-evident, and a prose text alternative of the process's trigger, actor goal, key handoffs, and outcomes for non-visual readers. Start with the persona's goal and expected result, then lay the normal flow left-to-right/top-to-bottom through numbered or otherwise obvious steps. Each message, event, and response is a separate directed arrow with a label in its direction; never merge a request and its response into one bidirectional relationship.
4. Use the documented BPMN-style Mermaid notation rather than icons or UML sequence syntax. A symbol or icon may support recognition but cannot replace an actor, task, event, gateway, or relationship label. Explain any deliberate notation variation in the legend and keep it consistent across related processes; split a structural/deployment concern into its own view instead of mixing it into the process flow.
5. Compose for the documentation screen, not a default portrait page: render the full flow at its expected size and split it into linked overview and domain-process views before making its text tiny. Keep comparable tasks and lanes visually comparable, and do not imply duration, volume, priority, or organisational authority through box size or placement unless an explicit label and evidence support that claim. Align lanes and related handoffs, preserve whitespace, and use a stable documentation style; a workshop sketch must be marked provisional.
6. Write process descriptions and scenario steps in simple, active language that the named persona can understand. Use the glossary's terms exactly, define an unfamiliar acronym at first use, and avoid synonyms, idioms, or internal method names. Start the document with the persona's goal, expected outcome, scope, and required response; then give the ordered normal and failure paths; state non-scope and prerequisite reading where needed.
7. Review a process with the people who perform, support, or depend on it. Begin by asking whether the actor goal and outcome are true in their work; then use open questions to check handoffs, alternatives, failures, and recovery. Treat a correction or dissent as useful evidence, restate it for confirmation, and record its owner and follow-up rather than inferring agreement from silence or communication style.
8. Use the process and its scenario as concrete evidence of user value, not as a persuasive substitute for it. Link assertions about performance, risk, cost, or compliance to a requirement, measurement, authoritative source, or ADR; state conditions, limitations, and residual risk. When alternatives exist, record their trade-offs and credible objections in the owning ADR or backlog issue rather than presenting the preferred flow as inevitable.
9. Add the scenario, told as what a persona does, acting only through what a real user has: HTTP, the Java client, Keycloak, Ansible, and read-only checks of PostgreSQL. Name its process, its deployment, its status, and the issue that makes it runnable, as the other scenarios do.
10. Add the test with `@EndToEndScenario(value = "E2E-<NN>", madeRunnableBy = "<backlog-slug>")`, `@Tag("pending")`, and a body that fails, because a pending test must never pass by accident.
11. Link the scenario from the process's "End-to-End Test" section.

## Implement a pending test

Do this in the issue the test names:

1. Write the test against the persona classes and the `EndToEndEnvironment` port. It does not name Docker or AWS.
2. Remove `@Tag("pending")`, and change the scenario's `Status: pending.` to `Status: implemented.`
3. Run it with `-De2e.target=docker`, and with `aws` if the environment exists. A scenario that an environment cannot run is reported as skipped with its reason, never as passed.

A test tagged `pending` must not stay green by being empty: never remove its failing body and keep the tag.

## When the architecture test fails

| It reports | Fix |
|---|---|
| A scenario has no test | Add the pending test |
| A test has no scenario | Add the scenario, or remove the test only if its process is gone |
| Two tests for one scenario | Keep one |
| The document and the tag disagree on pending | Make them agree with the truth: is it implemented? |
| It names an issue that does not exist, or differs from the document | Correct the slug. A done issue is found in `doc/changesets/` |
| A global process has no scenario | Add it. A domain process needs none |

Never make it pass by removing a scenario that still describes real behavior.

## Agents

* **Agents only with permission (maintainer, 2026-12-13):** never start a subagent or parallel agents on your own; ask the maintainer each time and start one only after an explicit yes. Do the work yourself otherwise.
