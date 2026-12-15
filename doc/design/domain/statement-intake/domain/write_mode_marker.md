# Write Mode Marker

`dom~write-mode-marker~1`

The Write Mode Marker is the block comment before the first word of a statement that chooses its transaction's write
mode (ADR-150): `/* sgc: async */` or `/* sgc: sync */`, in any letter case and spacing, and an asynchronous one may
carry the transaction's idempotency key, `/* sgc: async key='pay-4711' */`. Any other comment, and a `sgc:` comment that
is not the statement's first, is no marker; a statement without a marker is synchronous unless its session chose
otherwise. A leading `sgc:` comment with another value, or a key on a synchronous write, is refused with SQLSTATE
`42601` and `E-SGC-99`, since the client meant a marker and would otherwise get the other mode. Its rules are the
scenarios of [write_mode_marker.feature](write_mode_marker.feature), run by `WriteModeMarkerDomainAcceptanceTest`.

Needs: scn
