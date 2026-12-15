# Asynchronous Write Acceptance Domain Service

`dom~asynchronous-write-acceptance~1`

The Asynchronous Write Acceptance decides whether intake takes a write of a buffered schema asynchronously by its form,
after the intake validation's checks of its names, types, and values. Only a write whose answer is its row count alone,
which the apply runs later as the client sent it, is taken: one `INSERT` of a `VALUES` list, `UPDATE`, `DELETE`, or
`MERGE`, without `RETURNING`. Anything else, such as `TRUNCATE`, `INSERT ... SELECT`, a write with `RETURNING`, or
several statements in one request, is refused with SQLSTATE `0A000` and `E-SGC-93`, and nothing is buffered. The
plugin's grammar decides the form (`StatementAnalysis.plainWrite`). Its rules are the scenarios of
[asynchronous_write_acceptance_domain_service.feature](asynchronous_write_acceptance_domain_service.feature), run by
`AsynchronousWriteAcceptanceDomainServiceDomainAcceptanceTest`.

Needs: scn
