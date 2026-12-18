# Outcome Report

`dom~outcome-report~1`

The answer to `SHOW GATEWAY OUTCOME`: the outcomes the client may see, or a refusal
(show-the-outcome-of-an-asynchronous-transaction). Its `WAIT` is a PostgreSQL interval of whole milliseconds,
seconds, or minutes, such as `'500 ms'` or `'2 s'`, at most `sgc.gateway.buffer.read-your-writes-timeout`; any other
text is refused with SQLSTATE `22007` and `E-SGC-133`. Inside a transaction the statement is refused with `25001` and
`E-SGC-134`, because the gateway asks the client's session for its rights outside one. Its rules are the scenarios of
[outcome_report.feature](outcome_report.feature), run by `OutcomeReportDomainAcceptanceTest`.

Needs: scn
