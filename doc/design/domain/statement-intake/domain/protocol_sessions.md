# Protocol Sessions

`dom~protocol-sessions~1`

Protocol Sessions decides for the protocol sessions of one gateway instance (ADR-181), whose open sessions and drain
start the keeper holds: it admits a session while fewer than the session limit are open and the instance is not
draining, and refuses one more with SQLSTATE `53300`; when the instance drains, it refuses every new session, ends each
idle session at once, and ends a session in a transaction when that transaction ends or the drain timeout passes,
whichever comes first. Its rules are the scenarios of [protocol_sessions.feature](protocol_sessions.feature), run by
`ProtocolSessionsDomainAcceptanceTest`.

Needs: scn
