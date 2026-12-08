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

## Threat Model

[Threat Model](security/threat_model.md): what each compromise or mistake can reach, one row per threat.

## Security Requirements

A security requirement stays in the bounded context that owns it; one that no context owns lives in
`doc/design/domain/requirements/security/<requirement>/`. Each is listed under "Security Requirements" in
[System Requirements](../system_requirements.md).
