---
name: maintain-security-requirements
description: Keep the security assessment and the security requirements current - answer the nine assessment documents for a change, add each new threat as a thrt item in its document with the decisions that mitigate it, list open threats with their backlog issue, file security requirements, and check that SecurityAssessmentArchitectureTest and the trace pass. Use when planning or implementing an issue, writing a backlog issue, reviewing reference material, in every pre-merge audit, and when the user asks about security requirements or threats.
---

# Maintain the Security Requirements

The security assessment is nine traced documents (ADR-163, `dsn~security-assessment-documents~1`), linked from
`doc/design/security_considerations.md`. Every change keeps them current (`constr~every-change-is-security-assessed~1`);
`write-the-threat-model` completes them with STRIDE per trust boundary.

## The trace rules (`AGENTS.md`)

| Item | Lives in | Covers | Needs |
|---|---|---|---|
| requirement `req~` | its bounded context, `doc/design/domain/<context>/requirements/<req>/` | its feature | `scn`, plus `dsn` when a decision covers it |
| product-wide requirement | `doc/design/domain/requirements/global/<req>/` | the product feature | `scn` (+ `dsn`) |
| security requirement | its context, or `doc/design/domain/requirements/security/<req>/` when no context owns it; listed under "Security Requirements" in `doc/system_requirements.md` | its feature | `scn` (+ `dsn`) |
| constraint `constr~` | `doc/design/constraints.md` | — | `dsn` |
| threat `thrt~` | one of the nine documents in `doc/design/security/` | nothing: a root item | `dsn` |
| decision `dsn~` (ADR) | `doc/design/architecture_decisions.md` | at least one `req`, `constr`, or `thrt`; never nothing | `impl`, `utest`, `itest` as enforced |

Behavior a client sees is always a requirement with scenarios, never only an ADR. Code and test tags never point at a
`req~`. A threat reaches its ADRs through `Needs: dsn`: the ADR lists it under `Covers`, and the trace fails when it
has none.

## The nine documents

`affects_authentication_authorization`,
`introduces_or_modifies_sensitive_data_handling_security_relevant_processing_or_data_access_behavior`,
`impacts_external_interfaces_apis`, `involves_new_dependencies_or_services`, `affects_infrastructure_or_configuration`,
`data_at_rest_pii_and_local_persistence`, `accountability_compliance_and_auditability`,
`availability_and_failure_handling`, `tier_segregation_and_trusted_operator_boundary`.

Each has this shape, checked by `SecurityAssessmentArchitectureTest`:

1. the answer, `Yes.` or `No.`, with the reason;
2. `## Main Threats`: one `### <Threat>` heading each, with its `thrt~` ID, one sentence, its threat-model row
   (`doc/design/security/threat_model.md`), `Status:`, and `Needs: dsn`, but no `Covers`;
3. `## Required Controls`;
4. `## Mitigations`: a table of each threat and its decisions;
5. `## Residual Risk and Open Threats`: a threat without a decision yet is listed here with its backlog slug, not as a
   `thrt~` item.

## For every change

1. **Answer the nine documents** for the change, one line each, in the changeset's planning audit.
2. **For each "yes", find the threats:** what could an attacker, a compromised component, or a mistake do through this
   change? Name each by ADR-23 as what goes wrong (`the-gateway-trusts-an-unknown-database`).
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

## The checks that support it

* The pre-commit hook scans the staged changes for secrets (gitleaks), and `scripts/local-ci.sh` scans the branch's
  commits (ADR-165).
* Grype scans the dependencies before a merge, and Sonar reports security issues and hotspots, which are fixed, never
  suppressed without the maintainer.
* A false positive goes to `.gitleaksignore` or `.grype.yaml` only with the maintainer's confirmation and its reason.

## Do not

* define a `thrt~` outside the nine documents, or give it a `Covers:`;
* write an ADR that covers nothing;
* restate a decision's rule in a skill or backlog issue: refer to its ID;
* name other projects in these documents.
