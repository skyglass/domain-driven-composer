# Client Admission

`dom~client-admission~1`

A Client Admission decides which clients the identity provider admits to the database through the gateway (ADR-145).
With `role`, the default, a client is admitted only while its account is enabled and holds `ddc-gateway-client`; with
`none`, every login the database accepts is admitted. Admission can only refuse: the grants of the client's own
database role decide everything else. Its rules are the scenarios of [client_admission.feature](client_admission.feature),
run by `ClientAdmissionDomainAcceptanceTest`.

Needs: scn
