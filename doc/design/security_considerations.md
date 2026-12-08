# Security Considerations

The security requirements and threats of the gateway and the composer, one document per area. Each area answers whether
the product touches it, names its threats (`thrt~`, `Needs: dsn`), the controls required, and the mitigations that
cover them: existing decisions by their ID, or new `dsn~` items. The trace fails on a threat without a mitigation and on
a mitigation without its evidence. Every change updates them (`maintain-security-considerations`), and
`write-the-threat-model` completes them with STRIDE per trust boundary.

## Security Assessment

* [Authentication and Authorization](security/authentication_and_authorization.md)
* [Sensitive Data Handling](security/sensitive_data.md)
* [External Interfaces and APIs](security/external_interfaces.md)
* [New Dependencies and Services](security/dependencies_and_services.md)
* [Infrastructure and Configuration](security/infrastructure_and_configuration.md)

## Other Security Considerations

* [Data at Rest and Personal Data](security/data_at_rest.md)
* [Accountability and Audit](security/accountability_and_audit.md)
* [Availability and Failure Handling](security/availability_and_failure_handling.md)
* [Trust Boundaries](security/trust_boundaries.md)

## Security Requirements

A security requirement that clients see is a requirement of the bounded context it belongs to, with its scenarios there
(ADR-9), and is listed under "Security Requirements" in [System Requirements](../system_requirements.md).

## Residual Risk

* Token logins depend on a validator module that is still marked experimental, and most managed PostgreSQL services do
  not let a customer load one (`probe-postgresqls-openid-login`).
