# Buffered Registration End

`dom~buffered-registration-end~1`

The Buffered Registration End decides that a buffered schema's registration ends (ADR-149): only when the apply login
can no longer use the schema, because the DBA dropped it or revoked `USAGE` on it, and its applied position has
reached its log's last position, so no unapplied transaction is left behind. A schema the apply login may still use
keeps its registration, whatever its dead letters. An ended registration is told with the warning `W-SGC-119`, which
names the schema and its reference and says how to buffer it again. Its rules are the scenarios of
[buffered_registration_end.feature](buffered_registration_end.feature), run by
`BufferedRegistrationEndDomainAcceptanceTest`.

Needs: scn
