# Write Mode Marker

`dom~write-mode-marker~1`

The Write Mode Marker is the block comment before the first word of a statement that chooses its transaction's write
mode (ADR-150): `/* sgc: async */` or `/* sgc: sync */`, in any letter case and spacing, and an asynchronous one may
carry the transaction's idempotency key, `/* sgc: async key='pay-4711' */`, its producer with its epoch and sequence
number, `producer='payments-feed' epoch='1' seq='17'`, which come together, and its deadline, `deadline='5 s'`, in that
order, each optional. Any other comment, and a `sgc:` comment that
is not the statement's first, is no marker; a statement without a marker is synchronous unless its session chose
otherwise. A leading `sgc:` comment with another value, an attribute on a synchronous write, a producer without its epoch or
sequence number, a number that is not a positive whole number, or a deadline that is no duration, is refused with SQLSTATE
`42601` and `E-SGC-99`, since the client meant a marker and would otherwise get the other mode. Its rules are the
scenarios of [write_mode_marker.feature](write_mode_marker.feature), run by `WriteModeMarkerDomainAcceptanceTest`.

Needs: scn
