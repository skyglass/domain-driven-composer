---
name: maintain-security-considerations
description: Keep the security considerations current - answer the security areas' questions for a change, add each new threat as a thrt item with its mitigation (an existing ADR or constraint, or a new dsn item), list client-visible security requirements, and check that the trace proves every threat mitigated and every mitigation implemented and tested. Use when planning or implementing an issue, writing a backlog issue, reviewing reference material, in every pre-merge audit, and when the user asks about security requirements or threats.
---

# Maintain the Security Considerations

The security considerations are the product's security requirements as documents of their own, traced like everything
else (maintainer, 2026-12-08): `doc/design/security_considerations.md`, with one document per area in
`doc/design/security/`. Every change keeps them current; `write-the-threat-model` completes them with STRIDE per trust
boundary.

## The trace chain

| Item | Where | Links |
|---|---|---|
| `thrt~<threat>~1` | the area's document, `## Threats` | `Status:`, then `Needs: dsn` |
| mitigation | an existing ADR or constraint, or a new `dsn~<mitigation>~1` in the area's `## Mitigations` | `Covers:` the threat; a new `dsn` adds `Needs: impl, utest` or `itest` once `draft` |
| security requirement | a `req~` of the bounded context it belongs to, with its scenarios (ADR-9) | listed under "Security Requirements" in `doc/system_requirements.md` |

The trace fails on a threat that no mitigation covers and on a `draft` mitigation without its code and tests. A
decision never covers a requirement (`AGENTS.md`); a mitigation covers threats, constraints, or both.

## For every change

1. **Answer the areas** for the change, one line each, in the changeset's planning audit: authentication and
   authorization, sensitive data, external interfaces, new dependencies and services, infrastructure and configuration,
   data at rest, accountability and audit, availability and failure handling, trust boundaries. "No" needs no more.
2. **For each "yes", find the threats:** what could an attacker, a compromised component, or a mistake do through this
   change? Each threat becomes a `thrt~` item in its area, named by ADR-23 as what goes wrong
   (`the-gateway-trusts-an-unknown-database`).
3. **Mitigate each threat:** by an existing decision (add the threat to its `Covers:`), by a new `dsn~` item in the area
   with its evidence planned, or, when it is not in the issue's scope, by a backlog issue the maintainer confirms. A
   threat stays in the documents only with a mitigation; record an accepted risk under "Residual Risk" with the
   maintainer's confirmation.
4. **Required controls and applicable questions:** keep the area's lists in step with the threats.
5. **Prove it:** a mitigation that is implemented is promoted to `draft` with its tests (`[utest -> dsn~...]`,
   `[itest -> dsn~...]`); a refusal a client sees is a scenario of its requirement.
6. **Check:** run the trace; it lists each `thrt` without a mitigation as `(-dsn)`.

## The checks that support it

* The pre-commit hook scans the staged changes for secrets (gitleaks), and `scripts/local-ci.sh` scans the branch's
  commits (`dsn~secret-scan-of-every-commit~1`).
* Grype scans the dependencies before a merge, and Sonar reports security issues and hotspots, which are fixed, never
  suppressed without the maintainer.
* A finding that is a false positive goes to `.gitleaksignore` or `.grype.yaml` only with the maintainer's confirmation
  and its reason.

## Do not

* restate a mitigation's rule in a skill or backlog issue: refer to its ID;
* add a threat without a mitigation, or a mitigation tag to code that does not implement it;
* name other projects in these documents.
