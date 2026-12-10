# Neutral Protocol Admission

`dom~neutral-protocol-admission~1`

Neutral Protocol Admission decides what the gateway's WebSocket protocol lets in before a statement runs (ADR-152,
ADR-185): a handshake without an `Origin` header, as database drivers send it, or with an origin the installation
allows; a protocol version the gateway serves; and the login as a session's first message. It refuses everything
else with an error code and a mitigation. Its rules are the scenarios of
[neutral_protocol_admission.feature](neutral_protocol_admission.feature), run by
`NeutralProtocolAdmissionDomainAcceptanceTest`.

Needs: scn
