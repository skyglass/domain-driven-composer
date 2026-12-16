# Security Considerations

The security assessment of the gateway and the composer (ADR-163): nine documents, each answering whether the product
touches its area, with its main threats (`thrt~`, covering what they endanger, `Needs: dsn`), the controls required, a table of
the decisions that mitigate each threat, and the residual risk and open threats. A threat without a decision yet is an
open threat with its backlog slug, not a `thrt~` item. `SecurityAssessmentArchitectureTest` checks the shape, and the
trace checks that a decision covers every threat. Every change keeps them current (`maintain-security-requirements`).

## Security Assessment

* [Affects Authentication / Authorization](security/affects_authentication_authorization.md)
* [Introduces or Modifies Sensitive Data Handling, Security-Relevant Processing, or Data Access Behavior](security/introduces_or_modifies_sensitive_data_handling_security_relevant_processing_or_data_access_behavior.md)
* [Impacts External Interfaces / APIs](security/impacts_external_interfaces_apis.md)
* [Involves New Dependencies or Services](security/involves_new_dependencies_or_services.md)
* [Affects Infrastructure or Configuration](security/affects_infrastructure_or_configuration.md)
* [Data at Rest, PII, and Local Persistence](security/data_at_rest_pii_and_local_persistence.md)
* [Accountability, Compliance, and Auditability](security/accountability_compliance_and_auditability.md)
* [Availability and Failure Handling](security/availability_and_failure_handling.md)
* [Tier Segregation and Trusted-Operator Boundary](security/tier_segregation_and_trusted_operator_boundary.md)

## OWASP Review

The assessment is checked against the OWASP Top 10 (2021) and the OWASP API Security Top 10 (2023), over every surface
of the product: its APIs and protocols, logins, stored data, background jobs, configuration, secret store, and build
and release (ADR-167). Each category names the area that answers it, its threats (whose decisions are in their areas'
mitigations tables), and its open threats with the backlog issue that owns them, or why it does not apply.
`OwaspMappingArchitectureTest` checks the table. The owners of the open threats were confirmed by the maintainer on
2026-12-08, and each owning backlog issue lists the categories it answers. The review runs again in every merge review that touches an exposed
interface (`maintain-security-requirements`).

| Category | Area | Threats | Open threats or reason |
|---|---|---|---|
| A01:2021 Broken Access Control | [affects_authentication_authorization](security/affects_authentication_authorization.md) | `thrt~gateway-acts-with-rights-of-its-own~1` | Open: an administrator action without its role (`secure-the-administration-api-with-keycloak-roles`); an asynchronous write the client's own role may not make, applied by the apply login (`decide-asynchronous-writes-by-grant-snapshots`) |
| A02:2021 Cryptographic Failures | [affects_infrastructure_or_configuration](security/affects_infrastructure_or_configuration.md) | `thrt~the-gateway-trusts-an-unknown-database~1`, `thrt~channel-binding-is-downgraded~1` | Open: personal data readable at rest (`forget-personal-data-in-an-append-only-log`) |
| A03:2021 Injection | [introduces_or_modifies_sensitive_data_handling_security_relevant_processing_or_data_access_behavior](security/introduces_or_modifies_sensitive_data_handling_security_relevant_processing_or_data_access_behavior.md) | — | Open: SQL the gateway builds itself, in generated repositories and extension statements (`write-the-threat-model`); a client's own SQL runs with its own login and grants (ADR-58, ADR-145), so it is not injection |
| A04:2021 Insecure Design | [tier_segregation_and_trusted_operator_boundary](security/tier_segregation_and_trusted_operator_boundary.md) | `thrt~gateway-acts-with-rights-of-its-own~1`, `thrt~a-compromised-gateway-takes-the-secrets-it-holds~1`, `thrt~a-compromised-gateway-misuses-live-sessions~1` | Open: STRIDE per trust boundary (`write-the-threat-model`); every change is assessed (ADR-163, ADR-166); ADR-182 to ADR-184 proposed (`hold-no-reusable-secret-at-the-gateway`, `let-the-database-bound-what-a-compromised-gateway-can-do`, `harden-and-isolate-gateway-instances`) |
| A05:2021 Security Misconfiguration | [affects_infrastructure_or_configuration](security/affects_infrastructure_or_configuration.md) | `thrt~the-gateway-trusts-an-unknown-database~1` | Open: hardening of Traefik, Keycloak, and Vault (`write-the-threat-model`) |
| A06:2021 Vulnerable and Outdated Components | [involves_new_dependencies_or_services](security/involves_new_dependencies_or_services.md) | — | Open: a dependency with a known vulnerability, scanned by Grype before every merge, without a decision yet (`write-the-threat-model`) |
| A07:2021 Identification and Authentication Failures | [affects_authentication_authorization](security/affects_authentication_authorization.md) | `thrt~a-token-issued-for-another-purpose-logs-in~1`, `thrt~channel-binding-is-downgraded~1`, `thrt~a-token-session-outlives-its-token~1` | Mitigated: the gateway ends a token session when its token expires (GH-31, ADR-169) |
| A08:2021 Software and Data Integrity Failures | [data_at_rest_pii_and_local_persistence](security/data_at_rest_pii_and_local_persistence.md) | `thrt~a-replicated-transaction-is-altered~1`, `thrt~a-secret-is-committed-to-the-repository~1` | Open: a compromised build or release artifact (`write-the-threat-model`) |
| A09:2021 Security Logging and Monitoring Failures | [accountability_compliance_and_auditability](security/accountability_compliance_and_auditability.md) | `thrt~secrets-or-personal-data-reach-a-log~1` | Open: an administrator action that leaves no audit entry (`audit-administrator-actions-through-the-admin-rest-api`) |
| A10:2021 Server-Side Request Forgery | [impacts_external_interfaces_apis](security/impacts_external_interfaces_apis.md) | — | Not applicable: the gateway and the validator fetch only configured addresses (the issuer, Vault, object storage), never one a client supplies |
| API1:2023 Broken Object Level Authorization | [affects_authentication_authorization](security/affects_authentication_authorization.md) | `thrt~gateway-acts-with-rights-of-its-own~1` | Open: an administration object of another schema (`secure-the-administration-api-with-keycloak-roles`); client rows are authorized by PostgreSQL's grants (ADR-145) |
| API2:2023 Broken Authentication | [affects_authentication_authorization](security/affects_authentication_authorization.md) | `thrt~a-token-issued-for-another-purpose-logs-in~1`, `thrt~channel-binding-is-downgraded~1` | — |
| API3:2023 Broken Object Property Level Authorization | [impacts_external_interfaces_apis](security/impacts_external_interfaces_apis.md) | — | Open: a field a caller may not read or change (`build-the-rest-api-foundation-with-problem-details`, ADR-22, ADR-25) |
| API4:2023 Unrestricted Resource Consumption | [availability_and_failure_handling](security/availability_and_failure_handling.md) | `thrt~a-client-exhausts-the-gateways-resources~1` | Mitigated per instance by the protocol's session limit (ADR-181); open: one client can take every session of an instance until its role's `CONNECTION LIMIT` bounds it (`let-the-database-bound-what-a-compromised-gateway-can-do`) |
| API5:2023 Broken Function Level Authorization | [affects_authentication_authorization](security/affects_authentication_authorization.md) | — | Open: an administration function without its role (`secure-the-administration-api-with-keycloak-roles`, ADR-148) |
| API6:2023 Unrestricted Access to Sensitive Business Flows | [availability_and_failure_handling](security/availability_and_failure_handling.md) | `thrt~a-client-exhausts-the-gateways-resources~1` | Open: an administration flow repeated to harm, such as promoting a subscriber (`secure-the-administration-api-with-keycloak-roles`); a client's business flows are its own |
| API7:2023 Server-Side Request Forgery | [impacts_external_interfaces_apis](security/impacts_external_interfaces_apis.md) | — | Not applicable: as A10 |
| API8:2023 Security Misconfiguration | [affects_infrastructure_or_configuration](security/affects_infrastructure_or_configuration.md) | `thrt~the-gateway-trusts-an-unknown-database~1` | Open: as A05 (`write-the-threat-model`) |
| API9:2023 Improper Inventory Management | [impacts_external_interfaces_apis](security/impacts_external_interfaces_apis.md) | — | Open: an endpoint or protocol version outside the published documents (`build-the-rest-api-foundation-with-problem-details`, ADR-157, ADR-123, ADR-73) |
| API10:2023 Unsafe Consumption of APIs | [involves_new_dependencies_or_services](security/involves_new_dependencies_or_services.md) | `thrt~the-gateway-trusts-an-unknown-database~1` | Open: answers of Keycloak, Vault, and object storage taken unchecked (`write-the-threat-model`) |

## Threat Model

[Threat Model](security/threat_model.md): what each compromise or mistake can reach, one row per threat.

## Security Requirements

A security requirement stays in the bounded context that owns it; one that no context owns lives in
`doc/design/domain/requirements/security/<requirement>/`. Each is listed under "Security Requirements" in
[System Requirements](../system_requirements.md).
