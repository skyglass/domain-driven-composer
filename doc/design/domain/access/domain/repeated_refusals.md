# Repeated Refusals

`dom~repeated-refusals~1`

Repeated Refusals counts each client's refused logins within a sliding window of one minute, and tells when a client
reaches 20 refusals, once per window, so that one alert names a client that keeps being refused. A refusal older than
the window no longer counts, and a client that is not refused within the window is forgotten when many clients are
counted. Its rules are the scenarios of [repeated_refusals.feature](repeated_refusals.feature), run by
`RepeatedRefusalsDomainAcceptanceTest`.

Needs: scn
