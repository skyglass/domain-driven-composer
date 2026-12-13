---
name: maintain-security-requirements
description: Keep the security assessment and the security requirements current - answer the nine assessment documents for a change, add each new threat as a thrt item in its document with the decisions that mitigate it, list open threats with their backlog issue, file security requirements, and check that SecurityAssessmentArchitectureTest and the trace pass. Use when planning or implementing an issue, writing a backlog issue, reviewing reference material, in every pre-merge audit, and when the user asks about security requirements or threats.
---

# Maintain the Security Requirements

The security assessment is nine traced documents (ADR-163, `dsn~security-assessment-documents~1`), linked from
`doc/design/security_considerations.md`. Every change keeps them current (`constr~every-change-is-security-assessed~1`);
`write-the-threat-model` completes them with STRIDE per trust boundary.

## The trace rules (ADR-166, `AGENTS.md`)

| Item | Lives in | Covers | Needs |
|---|---|---|---|
| requirement `req~` | its bounded context, `doc/design/domain/<context>/requirements/<req>/` | its feature | `scn`, plus `dsn` and/or `thrt` when one covers it |
| product-wide requirement | `doc/design/domain/requirements/global/<req>/` | the product feature | `scn` (+ `dsn`, `thrt`) |
| security requirement | its context, or `doc/design/domain/requirements/security/<req>/` when no context owns it; listed under "Security Requirements" in `doc/system_requirements.md` | its feature | `scn` (+ `dsn`, `thrt`) |
| constraint `constr~` | `doc/design/constraints.md` | nothing: a root item, never an ADR | `dsn`, plus `thrt` when a threat covers it |
| threat `thrt~` | one of the nine documents in `doc/design/security/` | at least one item it endangers: a security requirement, a constraint, or the ADR whose protection it attacks | `dsn` |
| decision `dsn~` (ADR) | `doc/design/architecture_decisions.md` | at least one `req`, `constr`, `thrt`, or a broader `dsn` it refines or carries out, even while proposed; never nothing | draft or approved: `utest` or `itest`, and `impl` only where production code carries it, never as a placeholder; proposed: no evidence; plus `dsn` and/or `thrt` when one covers it |

No decision and no threat is created out of nowhere; an ADR has its `Covers` from the start, even while proposed, and
needs, once promoted to `draft`, `utest` or `itest`, and `impl` only where production code carries it, never as a
placeholder (ADR-166). Every covered item lists the covering type in its `Needs`, or the
trace reports unwanted coverage; chains of ADRs covering ADRs never form a cycle. A threat that attacks an ADR's
protection covers that ADR (which adds `thrt` to its `Needs`) and still needs its own mitigating decision. Behavior a
client sees is always a requirement with scenarios, never only an ADR. Code and test tags never point at a `req~`.

## The nine documents

`affects_authentication_authorization`,
`introduces_or_modifies_sensitive_data_handling_security_relevant_processing_or_data_access_behavior`,
`impacts_external_interfaces_apis`, `involves_new_dependencies_or_services`, `affects_infrastructure_or_configuration`,
`data_at_rest_pii_and_local_persistence`, `accountability_compliance_and_auditability`,
`availability_and_failure_handling`, `tier_segregation_and_trusted_operator_boundary`.

Each has this shape, checked by `SecurityAssessmentArchitectureTest`:

1. the answer, `Yes.` or `No.`, with the reason;
2. `## Main Threats`: one `### <Threat>` heading each, with its `thrt~` ID, one sentence, its threat-model row
   (`doc/design/security/threat_model.md`), `Status:`, `Covers:` (what it endangers), and `Needs: dsn`;
3. `## Required Controls`;
4. `## Mitigations`: a table of each threat and its decisions;
5. `## Residual Risk and Open Threats`: a threat without a decision yet is listed here with its backlog slug, not as a
   `thrt~` item.

## For every change

1. **Answer the nine documents** for the change, one line each, in the changeset's planning audit.
2. **For each "yes", find the threats:** what could an attacker, a compromised component, or a mistake do through this
   change? Name each by ADR-23 as what goes wrong (`the-gateway-trusts-an-unknown-database`), and let it cover what it
   endangers: a security requirement, a constraint, or the ADR whose protection it attacks; that item adds `thrt` to
   its `Needs`.
3. **Mitigate each threat by a decision:** an existing ADR adds it to its `Covers:`, or a new ADR does. Add its row to
   the threat model and to the document's mitigations table. A threat without a decision in the issue's scope is an
   open threat with a backlog issue the maintainer confirms; an accepted risk goes under "Residual Risk" only with the
   maintainer's confirmation.
4. **Keep the required controls** in step with the threats.
5. **Security requirements:** a refusal or protection a client sees is a `req~` with scenarios, filed by the table
   above and listed under "Security Requirements".
6. **Prove it:** a mitigating ADR that is implemented is promoted to `draft` with its tests (`[utest -> dsn~...]`,
   `[itest -> dsn~...]`). Run `SecurityAssessmentArchitectureTest` and the trace, which lists each uncovered `thrt` as
   `(-dsn)`.

## Findings of the security checks (ADR-168)

* A finding of gitleaks, Grype, SonarQube (an issue or a hotspot), zizmor, or a ZAP scan that the maintainer does not
  confirm as a false positive is a security concern, not only a fix.
* Record it as a threat (`thrt~`) named after what goes wrong, in its assessment area; the decision that fixes or
  mitigates it, in that area's mitigations table; and a security requirement with scenarios when a client can observe
  it.
* A fix that comes later makes it an open threat naming the backlog issue that will fix it. An accepted risk is
  recorded only with the maintainer's confirmation.
* The commit that fixes a finding names its threat.
* False positives go to `.gitleaksignore` or `.grype.yaml` only with the maintainer's confirmation of that exact
  finding; a Sonar finding is never suppressed without the maintainer.

## OWASP review (ADR-167)

* The assessment is checked against the OWASP Top 10 (2021, A01 to A10) and the OWASP API Security Top 10 (2023, API1
  to API10), over every surface of the product: its APIs and protocols, logins, stored data, background jobs,
  configuration, secret store, and build and release.
* Each category is a row of the "OWASP Review" table in `doc/design/security_considerations.md`: the area that answers
  it, its threats (with their decisions in the area's mitigations table), its open threats with the backlog issue that
  owns them, or why it does not apply. `OwaspMappingArchitectureTest` checks the table.
* A missing concern becomes a threat with its decision, or an open threat with the backlog issue that owns it,
  confirmed by the maintainer; a client-observable one also gets a security requirement with scenarios.
* Every merge review that touches an exposed interface runs the review again for the categories that interface meets.

## The checks that support it

* The pre-commit hook scans the staged changes for secrets (gitleaks), and `scripts/local-ci.sh` scans the branch's
  commits (ADR-165).
* Grype scans the dependencies before a merge, and Sonar reports security issues and hotspots, which are fixed, never
  suppressed without the maintainer.
* A false positive goes to `.gitleaksignore` or `.grype.yaml` only with the maintainer's confirmation and its reason.

## Do not

* define a `thrt~` outside the nine documents, or leave it covering nothing;
* write an ADR that covers nothing;
* restate a decision's rule in a skill or backlog issue: refer to its ID;
* name other projects in these documents.

## Agents

* **Agents only with permission (maintainer, 2026-12-13):** never start a subagent or parallel agents on your own; ask the maintainer each time and start one only after an explicit yes. Do the work yourself otherwise.
